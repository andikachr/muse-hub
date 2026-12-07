package id.gegevision.musehub;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Layar Pengaturan (v1.5.0) — portir panel Pengaturan Muse Hub
 * desktop (index.html `.setpanel`, 7 panel sejak v1.5.6; urutan menu
 * hasil perombakan 5 Des) ke HP, sejauh masuk akal:
 *
 *   1. Pembaruan   — versi terpasang + Cek pembaruan (API publik GitHub
 *                    repo andikachr/muse-hub, semantik lib/updater.js:
 *                    normalisasi versi + banding per segmen; kegagalan
 *                    jaringan diam menjadi status jujur). CATATAN JUJUR:
 *                    rilis GitHub repo itu adalah rilis DESKTOP — panel
 *                    ini murni penunjuk status versi, tidak menawarkan
 *                    unduh APK dan tidak mengunduh apa pun.
 *   2. Tampilan    — Mode gelap desktop (sidebar .mode/#darkSwitch):
 *                    pilihan Terang/Gelap/Sistem (Task 18: Sistem
 *                    mengikuti tema sistem perangkat), disimpan,
 *                    berlaku ke semua layar termasuk jendela akun
 *                    (preferensi dibaca ulang di tiap proses lewat
 *                    berkas bersama). Panel ini juga memuat pemilih
 *                    Wallpaper Beranda (Bawaan + 5 gradasi orisinal)
 *                    dan saklar Tampilan kartu (Daftar/Grid).
 *   3. Bahasa      — ID/EN (desktop: panel Bahasa, kamus i18n-dict).
 *   4. Catatan Pembaruan — riwayat versi APK (CatatanRilis; aturan
 *                    desktop R23: hanya keberhasilan yang tampil).
 *   5. Data & Sesi — teks desktop dataBody1/dataBody2 disesuaikan ke
 *                    perangkat ini.
 *   6. Tentang     — merek + versi + pengembang (panel Tentang desktop).
 *   7. Sosial Media — tautan akun pengembang (panel desktop).
 *   8. Kode Sumber — tautan repo + rilis (panel desktop).
 *
 * Panel yang TIDAK dibawa, beserta alasannya (dicatat di PETA-PARITAS):
 * Label Divisi (muncul bersama label papan; warna aksen per akun
 * diedit dari menu tekan-lama kartu — padanan APK-nya), Pintasan
 * Keyboard (tidak ada keyboard fisik di HP).
 *
 * v1.6.0 menambah panel Sumber Data Papan (urutan ke-4, sesudah
 * Bahasa): impor manual berkas hub-data.json lewat pemilih berkas
 * Android + ekspor berkas keputusan keluar lewat share sheet. TIDAK
 * ada jalur sinkron otomatis VM → HP (VM tidak bisa dijangkau
 * perangkat; snapshot papan tidak boleh naik ke tempat publik) —
 * panel ini adalah padanan jujurnya di HP.
 *
 * Task 12 menambah panel Notifikasi (urutan sesudah Bahasa, sebelum
 * Sumber Data Papan): saklar "Notifikasi pesan akun", default MATI
 * (sama seperti Musenatix). Bila hidup, balasan selesai di akun yang
 * jendelanya tidak dibuka memunculkan notifikasi sistem + chime;
 * hanya akun login, cooldown 5 menit per slot. String panel ini
 * ditulis inline ID/EN di sini (pola BroadcastActivity) — Bahasa.java
 * tidak diubah task ini.
 */
public class PengaturanActivity extends Activity {

    private static final String REPO = "andikachr/muse-hub";
    private static final String URL_RILIS_TERBARU =
            "https://github.com/" + REPO + "/releases/latest";
    private static final String URL_SEMUA_RILIS =
            "https://github.com/" + REPO + "/releases";
    private static final String URL_REPO = "https://github.com/" + REPO;

    /** Extra: minta layar menggulir ke panel tertentu sesudah dibangun. */
    public static final String EXTRA_GULIR = "gulir";
    public static final String GULIR_SUMBER_PAPAN = "sumber-papan";
    private static final int MINTA_IMPOR = 41;

    private TextView statusUpd;
    private TextView tombolRilis;
    private String modeAwal;
    private LinearLayout panelSumberPapanRef;
    private boolean gulirKeSumberPapan;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Tema.muat(this);
        modeAwal = Tema.tandaMode();
        gulirKeSumberPapan = getIntent() != null
                && GULIR_SUMBER_PAPAN.equals(getIntent().getStringExtra(EXTRA_GULIR));
        bangun();
        if (gulirKeSumberPapan) {
            gulirKeSumberPapan = false;
            gulirKePanel(panelSumberPapanRef);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Tema/bahasa tidak bisa berubah dari dalam layar ini tanpa
        // membangun ulang (tombolnya ada di sini), tapi jaga konsistensi
        // bila preferensi berubah dari jalur lain.
        if (!Tema.tandaMode().equals(modeAwal)) {
            recreate();
        }
    }

    // ---------- kerangka ----------

    private void bangun() {
        Tema.muat(this);
        Tema.aturBar(this, Tema.BG);

        // Struktur mengikuti Beranda yang terbukti: ScrollView sebagai
        // akar, satu kolom vertikal berisi bilah atas + garis + isi.
        // (Versi pertama memakai kolom akar + ScrollView berbobot dan
        // bilah berbungkus — di MuMu tampilannya runtuh, hanya tombol
        // Kembali yang terlihat; pola Beranda dipakai ulang apa adanya.)
        ScrollView gulir = new ScrollView(this);
        gulirRef = gulir;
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

        TextView judul = teks(Bahasa.t("pengaturan"), 21, true, Tema.TXT);
        isi.addView(judul);
        TextView sub = teks(Bahasa.t("pengaturanSub"), 12.5f, false, Tema.SUB);
        isi.addView(sub, marginAtas(4));

        isi.addView(panelPembaruan(), marginAtas(20));
        isi.addView(panelTampilan(), marginAtas(14));
        isi.addView(panelBahasa(), marginAtas(14));
        isi.addView(panelNotifikasiPesan(), marginAtas(14));
        isi.addView(panelSumberPapan(), marginAtas(14));
        isi.addView(panelCatatan(), marginAtas(14));
        isi.addView(panelData(), marginAtas(14));
        isi.addView(panelTentang(), marginAtas(14));
        isi.addView(panelSosial(), marginAtas(14));
        isi.addView(panelSumber(), marginAtas(14));

        setContentView(gulir);
    }

    /** Bilah atas seperti jendela akun: kembali + ikon merek + nama.
     *  Pola persis bilah AccountActivity (tinggi tetap, anak langsung). */
    private View barAtas() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), 0, dp(12), 0);
        bar.setBackgroundColor(Tema.PANEL);

        TextView kembali = Tema.tombolKecil(this, "← " + kembaliTeks());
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

        TextView nama = teks("Muse Hub — " + Bahasa.t("pengaturan"),
                14.5f, true, Tema.TXT);
        LinearLayout.LayoutParams lpNama = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lpNama.leftMargin = dp(9);
        bar.addView(nama, lpNama);
        return bar;
    }

    private String kembaliTeks() {
        return Bahasa.inggris() ? "Back" : "Kembali";
    }

    // ---------- panel ----------

    /** Kepala panel: judul 15sp/700 + badan, mengikuti .setpanel desktop. */
    private LinearLayout panelBaru(String judulPanel) {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(16), dp(14), dp(16), dp(14));
        p.setBackground(Tema.latarPanel(this, 14));
        p.addView(teks(judulPanel, 15, true, Tema.TXT));
        return p;
    }

    private View panelPembaruan() {
        LinearLayout p = panelBaru(Bahasa.t("updJudul"));
        p.addView(teks(Bahasa.t("updTerpasang").replace("{v}", "v" + Versi.NAMA),
                13, false, Tema.TXT), marginAtas(8));
        p.addView(teks(Bahasa.t("updIsi"), 12.5f, false, Tema.SUB), marginAtas(6));
        p.addView(teks(Bahasa.t("updCatatanDesktop"), 12.5f, false, Tema.SUB),
                marginAtas(6));

        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        baris.setGravity(Gravity.CENTER_VERTICAL);
        final TextView cek = Tema.tombol(this, Bahasa.t("cekPembaruan"), false);
        cek.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cekPembaruan(cek);
            }
        });
        baris.addView(cek);
        TextView log = Tema.tombolKecil(this, Bahasa.t("lihatCatatan"));
        LinearLayout.LayoutParams lpLog = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lpLog.leftMargin = dp(8);
        log.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                gulirKeCatatan();
            }
        });
        baris.addView(log, lpLog);
        p.addView(baris, marginAtas(12));

        statusUpd = teks("", 12.5f, false, Tema.SUB);
        statusUpd.setVisibility(View.GONE);
        p.addView(statusUpd, marginAtas(10));

        tombolRilis = Tema.tombolKecil(this, Bahasa.t("bukaRilis"));
        tombolRilis.setVisibility(View.GONE);
        tombolRilis.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaUrl(URL_RILIS_TERBARU);
            }
        });
        p.addView(tombolRilis, marginAtas(8));

        TextView semua = Tema.tombolKecil(this, Bahasa.t("semuaRilis"));
        semua.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaUrl(URL_SEMUA_RILIS);
            }
        });
        LinearLayout baris2 = new LinearLayout(this);
        baris2.setOrientation(LinearLayout.HORIZONTAL);
        baris2.addView(semua);
        p.addView(baris2, marginAtas(8));
        return p;
    }

    /**
     * Panel Tampilan (Task 18): tiga blok — Tema (Terang/Gelap/Sistem),
     * Wallpaper Beranda (Bawaan + 5 gradasi orisinal), dan Tampilan
     * kartu (Daftar/Grid). Tema disimpan lalu layar dibangun ulang
     * (recreate, pola lama); wallpaper + tampilan kartu disimpan dan
     * tandanya diperbarui di tempat (Beranda menerapkannya saat
     * kembali tampil). String blok baru ditulis inline ID/EN di sini
     * (pola panelNotifikasiPesan) — Bahasa.java di luar daftar file
     * Step 5 brief tugas ini.
     */
    private TextView[] tandaWp = new TextView[6];

    private View panelTampilan() {
        LinearLayout p = panelBaru(Bahasa.t("tampilan"));
        p.addView(teks(Bahasa.t("temaIsi"), 12.5f, false, Tema.SUB), marginAtas(6));

        // --- Tema: Terang / Gelap / Sistem ---
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        baris.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = teks(Bahasa.inggris() ? "Theme" : "Tema",
                13.5f, true, Tema.TXT);
        baris.addView(label, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView terang = Tema.tombolKecil(this, Bahasa.t("terang"));
        final TextView gelap = Tema.tombolKecil(this, Bahasa.t("gelap"));
        final TextView sistem = Tema.tombolKecil(this,
                Bahasa.inggris() ? "System" : "Sistem");
        tandaiSegmen3(temaAktif(terang, gelap, sistem), terang, gelap, sistem);
        terang.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!Preferensi.TEMA_TERANG.equals(Preferensi.tema)) {
                    Preferensi.aturTema(PengaturanActivity.this,
                            Preferensi.TEMA_TERANG);
                    recreate();
                }
            }
        });
        gelap.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!Preferensi.TEMA_GELAP.equals(Preferensi.tema)) {
                    Preferensi.aturTema(PengaturanActivity.this,
                            Preferensi.TEMA_GELAP);
                    recreate();
                }
            }
        });
        sistem.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!Preferensi.TEMA_SISTEM.equals(Preferensi.tema)) {
                    Preferensi.aturTema(PengaturanActivity.this,
                            Preferensi.TEMA_SISTEM);
                    recreate();
                }
            }
        });
        baris.addView(terang);
        LinearLayout.LayoutParams lpG = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lpG.leftMargin = dp(8);
        baris.addView(gelap, lpG);
        LinearLayout.LayoutParams lpS = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lpS.leftMargin = dp(8);
        baris.addView(sistem, lpS);
        p.addView(baris, marginAtas(12));

        // --- Wallpaper Beranda: Bawaan + Gradasi 1..5 ---
        TextView judulWp = teks(Bahasa.inggris()
                        ? "Home wallpaper" : "Wallpaper Beranda",
                13.5f, true, Tema.TXT);
        p.addView(judulWp, marginAtas(16));
        p.addView(teks(Bahasa.inggris()
                        ? "Home page background. Gradients are built from "
                                + "XML, no outside images. Cards stay solid "
                                + "so text stays readable."
                        : "Latar halaman Beranda. Gradasi dibuat dari XML, "
                                + "tanpa gambar luar. Kartu tetap solid "
                                + "supaya teks tetap terbaca.",
                12.5f, false, Tema.SUB), marginAtas(4));
        for (int i = 0; i <= Preferensi.WALLPAPER_MAKS; i++) {
            p.addView(barisWallpaper(i), marginAtas(8));
        }

        // --- Tampilan kartu: Daftar / Grid ---
        TextView judulTp = teks(Bahasa.inggris()
                        ? "Card layout" : "Tampilan kartu",
                13.5f, true, Tema.TXT);
        p.addView(judulTp, marginAtas(16));
        p.addView(teks(Bahasa.inggris()
                        ? "How account cards are arranged on the Home page."
                        : "Susunan kartu akun di halaman Beranda.",
                12.5f, false, Tema.SUB), marginAtas(4));
        LinearLayout barisTp = new LinearLayout(this);
        barisTp.setOrientation(LinearLayout.HORIZONTAL);
        barisTp.setGravity(Gravity.CENTER_VERTICAL);
        final TextView daftar = Tema.tombolKecil(this,
                Bahasa.inggris() ? "List" : "Daftar");
        final TextView grid = Tema.tombolKecil(this, "Grid");
        tandaiSegmen(Preferensi.TAMPILAN_GRID.equals(Preferensi.tampilan)
                        ? grid : daftar,
                Preferensi.TAMPILAN_GRID.equals(Preferensi.tampilan)
                        ? daftar : grid);
        daftar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!Preferensi.TAMPILAN_LIST.equals(Preferensi.tampilan)) {
                    Preferensi.aturTampilan(PengaturanActivity.this,
                            Preferensi.TAMPILAN_LIST);
                    tandaiSegmen(daftar, grid);
                }
            }
        });
        grid.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!Preferensi.TAMPILAN_GRID.equals(Preferensi.tampilan)) {
                    Preferensi.aturTampilan(PengaturanActivity.this,
                            Preferensi.TAMPILAN_GRID);
                    tandaiSegmen(grid, daftar);
                }
            }
        });
        barisTp.addView(daftar);
        LinearLayout.LayoutParams lpGr = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lpGr.leftMargin = dp(8);
        barisTp.addView(grid, lpGr);
        p.addView(barisTp, marginAtas(12));
        return p;
    }

    /** Tombol tema yang sedang aktif (Terang/Gelap/Sistem). */
    private TextView temaAktif(TextView terang, TextView gelap, TextView sistem) {
        if (Preferensi.TEMA_GELAP.equals(Preferensi.tema)) return gelap;
        if (Preferensi.TEMA_SISTEM.equals(Preferensi.tema)) return sistem;
        return terang;
    }

    /** Pilihan segmen aktif ditandai latar aksen + teks putih (3 tombol). */
    private void tandaiSegmen3(TextView aktif, TextView... lain) {
        aktif.setBackground(Tema.latarTombolUtama(this));
        aktif.setTextColor(0xFFFFFFFF);
        for (TextView t : lain) {
            if (t == aktif) continue;
            t.setBackground(Tema.latarTombolKecil(this));
            t.setTextColor(Tema.TXT);
        }
    }

    /** Satu baris pilihan wallpaper: petak contoh + label + tanda ✓ aktif. */
    private View barisWallpaper(final int n) {
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        baris.setGravity(Gravity.CENTER_VERTICAL);
        baris.setClickable(true);
        baris.setFocusable(true);
        baris.setPadding(dp(4), dp(6), dp(4), dp(6));

        baris.addView(petakWallpaper(n), new LinearLayout.LayoutParams(dp(28), dp(28)));

        String labelWp = n == 0
                ? (Bahasa.inggris() ? "Default" : "Bawaan")
                : (Bahasa.inggris() ? "Gradient " + n : "Gradasi " + n);
        TextView label = teks(labelWp, 13.5f, false, Tema.TXT);
        LinearLayout.LayoutParams lpL = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpL.leftMargin = dp(11);
        baris.addView(label, lpL);

        TextView tanda = teks("", 16, true, Tema.ACCENT);
        tandaWp[n] = tanda;
        baris.addView(tanda);
        tandaiWallpaper();

        baris.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Preferensi.wallpaper != n) {
                    Preferensi.aturWallpaper(PengaturanActivity.this, n);
                    tandaiWallpaper();
                }
            }
        });
        return baris;
    }

    /** Perbarui tanda ✓ di baris wallpaper sesuai pilihan aktif. */
    private void tandaiWallpaper() {
        for (int i = 0; i < tandaWp.length; i++) {
            if (tandaWp[i] != null) {
                tandaWp[i].setText(Preferensi.wallpaper == i ? "✓" : "");
            }
        }
    }

    /** Petak contoh wallpaper 28dp: gradasi XML / warna --bg, sudut 6dp. */
    private View petakWallpaper(int n) {
        View v = new View(this);
        if (n == 0) {
            v.setBackgroundColor(Tema.BG);
        } else {
            v.setBackgroundResource(Tema.wallpaperRes(n));
        }
        final int radius = dp(6);
        v.setClipToOutline(true);
        v.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        return v;
    }

    private View panelBahasa() {
        LinearLayout p = panelBaru(Bahasa.t("bahasaJudul"));
        p.addView(teks(Bahasa.t("bahasaIsi"), 12.5f, false, Tema.SUB), marginAtas(6));
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        final TextView idBtn = Tema.tombolKecil(this, "Bahasa Indonesia");
        final TextView enBtn = Tema.tombolKecil(this, "English");
        TextView aktif = Bahasa.inggris() ? enBtn : idBtn;
        TextView pasif = Bahasa.inggris() ? idBtn : enBtn;
        aktif.setBackground(Tema.latarTombolUtama(this));
        aktif.setTextColor(0xFFFFFFFF);
        pasif.setBackground(Tema.latarTombolKecil(this));
        pasif.setTextColor(Tema.TXT);
        idBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Bahasa.inggris()) {
                    Preferensi.aturBahasa(PengaturanActivity.this,
                            Preferensi.BAHASA_ID);
                    recreate();
                }
            }
        });
        enBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!Bahasa.inggris()) {
                    Preferensi.aturBahasa(PengaturanActivity.this,
                            Preferensi.BAHASA_EN);
                    recreate();
                }
            }
        });
        baris.addView(idBtn);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(8);
        baris.addView(enBtn, lp);
        p.addView(baris, marginAtas(12));
        return p;
    }

    private LinearLayout panelCatatanRef;
    private ScrollView gulirRef;

    // ---------- Notifikasi pesan akun (Task 12) ----------

    /**
     * Panel Notifikasi — saklar "Notifikasi pesan akun", default MATI
     * (sama seperti Musenatix). Bila hidup, balasan yang selesai di
     * akun yang jendelanya sedang tidak dibuka memunculkan notifikasi
     * sistem berisi cuplikan balasan, disertai bunyi chime. Hanya
     * untuk akun yang sudah login; tiap slot dibatasi satu notifikasi
     * per 5 menit. String inline ID/EN (pola BroadcastActivity);
     * segmen Mati/Hidup mengikuti gaya segmen Terang/Gelap.
     * Pilihan disimpan langsung (Preferensi.aturNotifikasiPesan) dan
     * tampilan segmen diperbarui di tempat — tanpa recreate, karena
     * tidak ada tema/bahasa yang berubah.
     */
    private View panelNotifikasiPesan() {
        LinearLayout p = panelBaru(
                Bahasa.inggris() ? "Notifications" : "Notifikasi");
        p.addView(teks(Bahasa.inggris()
                ? "When on, a finished reply in an account whose window "
                        + "is not open shows a system notification with a "
                        + "snippet of the reply, plus a chime sound. Only "
                        + "for signed-in accounts; each slot is limited to "
                        + "one notification per 5 minutes. Off by default "
                        + "— turn it on only if you want to be told."
                : "Bila hidup, balasan yang selesai di akun yang "
                        + "jendelanya sedang tidak dibuka memunculkan "
                        + "notifikasi sistem berisi cuplikan balasan, "
                        + "disertai bunyi chime. Hanya untuk akun yang "
                        + "sudah login; tiap slot dibatasi satu notifikasi "
                        + "per 5 menit. Mati secara bawaan — hidupkan "
                        + "hanya bila kamu mau diberitahu.",
                12.5f, false, Tema.SUB), marginAtas(6));

        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        baris.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = teks(Bahasa.inggris()
                        ? "Account message notifications"
                        : "Notifikasi pesan akun",
                13.5f, true, Tema.TXT);
        baris.addView(label, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView mati = Tema.tombolKecil(this,
                Bahasa.inggris() ? "Off" : "Mati");
        final TextView hidup = Tema.tombolKecil(this,
                Bahasa.inggris() ? "On" : "Hidup");
        tandaiSegmen(Preferensi.notifikasiPesan ? hidup : mati,
                Preferensi.notifikasiPesan ? mati : hidup);
        mati.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Preferensi.notifikasiPesan) {
                    Preferensi.aturNotifikasiPesan(
                            PengaturanActivity.this, false);
                    tandaiSegmen(mati, hidup);
                }
            }
        });
        hidup.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!Preferensi.notifikasiPesan) {
                    Preferensi.aturNotifikasiPesan(
                            PengaturanActivity.this, true);
                    tandaiSegmen(hidup, mati);
                }
            }
        });
        baris.addView(mati);
        LinearLayout.LayoutParams lpH = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lpH.leftMargin = dp(8);
        baris.addView(hidup, lpH);
        p.addView(baris, marginAtas(12));
        return p;
    }

    /** Pilihan segmen aktif ditandai latar aksen + teks putih. */
    private void tandaiSegmen(TextView aktif, TextView pasif) {
        aktif.setBackground(Tema.latarTombolUtama(this));
        aktif.setTextColor(0xFFFFFFFF);
        pasif.setBackground(Tema.latarTombolKecil(this));
        pasif.setTextColor(Tema.TXT);
    }

    private View panelCatatan() {
        LinearLayout p = panelBaru(Bahasa.t("catatanJudul"));
        panelCatatanRef = p;
        p.addView(teks(Bahasa.t("catatanIsi"), 12.5f, false, Tema.SUB), marginAtas(6));
        boolean pertama = true;
        for (CatatanRilis.Entri e : CatatanRilis.DAFTAR) {
            LinearLayout blok = new LinearLayout(this);
            blok.setOrientation(LinearLayout.VERTICAL);
            LinearLayout kepala = new LinearLayout(this);
            kepala.setOrientation(LinearLayout.HORIZONTAL);
            kepala.setGravity(Gravity.CENTER_VERTICAL);
            kepala.addView(teks("v" + e.versi, 13.5f, true, Tema.TXT));
            TextView tgl = teks(e.tanggal, 11.5f, false, Tema.MUT);
            LinearLayout.LayoutParams lpT = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lpT.leftMargin = dp(8);
            kepala.addView(tgl, lpT);
            if (Versi.NAMA.equals(e.versi)) {
                TextView pil = new TextView(this);
                pil.setText(Bahasa.t("versiKamu"));
                pil.setTextSize(11);
                pil.setTypeface(pil.getTypeface(), Typeface.BOLD);
                pil.setTextColor(Tema.GREEN_D);
                pil.setBackground(latarPil());
                pil.setPadding(dp(8), dp(2), dp(8), dp(2));
                LinearLayout.LayoutParams lpP = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                lpP.leftMargin = dp(8);
                kepala.addView(pil, lpP);
            }
            blok.addView(kepala);
            for (String b : e.butir()) {
                TextView baris = teks("• " + b, 12.5f, false, Tema.SUB);
                blok.addView(baris, marginAtas(4));
            }
            p.addView(blok, marginAtas(pertama ? 10 : 16));
            pertama = false;
        }
        return p;
    }

    private android.graphics.drawable.Drawable latarPil() {
        android.graphics.drawable.GradientDrawable d =
                new android.graphics.drawable.GradientDrawable();
        d.setColor(Tema.GREEN_BG);
        d.setCornerRadius(dp(999));
        return d;
    }

    private View panelData() {
        LinearLayout p = panelBaru(Bahasa.t("dataJudul"));
        p.addView(teks(Bahasa.t("dataIsi1"), 12.5f, false, Tema.SUB), marginAtas(6));
        p.addView(teks(Bahasa.t("dataIsi2"), 12.5f, false, Tema.SUB), marginAtas(6));
        return p;
    }

    private View panelTentang() {
        LinearLayout p = panelBaru("Muse Hub");
        android.widget.ImageView iv = new android.widget.ImageView(this);
        iv.setImageResource(R.mipmap.ic_launcher);
        p.addView(iv, new LinearLayout.LayoutParams(dp(54), dp(54)));
        p.addView(teks("Muse Hub", 16, true, Tema.TXT), marginAtas(10));
        p.addView(teks(Bahasa.t("tentangVersi").replace("{v}", "v" + Versi.NAMA),
                12.5f, false, Tema.SUB), marginAtas(2));
        p.addView(teks(Bahasa.t("devBy"), 12.5f, false, Tema.SUB), marginAtas(2));
        p.addView(teks(Bahasa.t("devAbout"), 12.5f, false, Tema.SUB), marginAtas(8));
        p.addView(teks(Bahasa.t("devPrivate"), 12.5f, false, Tema.SUB), marginAtas(6));
        return p;
    }

    private View panelSosial() {
        LinearLayout p = panelBaru(Bahasa.t("sosialJudul"));
        p.addView(teks(Bahasa.t("sosialIsi"), 12.5f, false, Tema.SUB), marginAtas(6));
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        baris.addView(tombolSosial("Instagram",
                "https://www.instagram.com/indikichristiiwin"));
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp1.leftMargin = dp(8);
        baris.addView(tombolSosial("Threads",
                "https://www.threads.com/@indikichristiiwin"), lp1);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp2.leftMargin = dp(8);
        baris.addView(tombolSosial("TikTok",
                "https://www.tiktok.com/@indikichristiiwin"), lp2);
        p.addView(baris, marginAtas(12));
        return p;
    }

    private TextView tombolSosial(String label, final String url) {
        TextView b = Tema.tombolKecil(this, label);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaUrl(url);
            }
        });
        return b;
    }

    private View panelSumber() {
        LinearLayout p = panelBaru(Bahasa.t("sumberJudul"));
        p.addView(teks(Bahasa.t("sumberIsi"), 12.5f, false, Tema.SUB), marginAtas(6));
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        TextView gh = Tema.tombolKecil(this, Bahasa.t("sumberGithub"));
        gh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaUrl(URL_REPO);
            }
        });
        baris.addView(gh);
        TextView rel = Tema.tombolKecil(this, Bahasa.t("rilisUnduhan"));
        rel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaUrl(URL_SEMUA_RILIS);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(8);
        baris.addView(rel, lp);
        p.addView(baris, marginAtas(12));
        return p;
    }

    // ---------- Sumber Data Papan (v1.6.0) ----------

    /**
     * Panel Sumber Data Papan — padanan HP dari panel desktop:
     * status berkas data aktif (cap diperbarui + hitungan papan/item
     * dari payload-nya sendiri), tombol Impor berkas (SAF), dan
     * ekspor berkas keputusan keluar lewat share sheet. Desktop
     * mengganti LOKASI berkas; di HP berkasnya hidup di penyimpanan
     * aplikasi dan diganti dengan impor ulang — itu yang ditulis
     * jujur di badan panelnya.
     */
    private View panelSumberPapan() {
        LinearLayout p = panelBaru(Bahasa.t("sumberPapanJudul"));
        panelSumberPapanRef = p;
        p.addView(teks(Bahasa.t("sumberPapanIsi"), 12.5f, false, Tema.SUB),
                marginAtas(6));

        DataPapan data = DataPapan.muat(this);
        if (data != null) {
            int menunggu = 0;
            for (DataPapan.Papan b : data.papan) {
                menunggu += b.menunggu.size();
            }
            String when = DataPapan.labelDiperbarui(data.dieksporPada);
            String status = when.isEmpty()
                    ? Bahasa.t("sumberPapanAdaTanpaWaktu")
                    : Bahasa.t("sumberPapanAda").replace("{when}", when);
            status = status
                    .replace("{papan}", String.valueOf(data.papan.size()))
                    .replace("{menunggu}", String.valueOf(menunggu));
            TextView st = teks(status, 12.5f, true, Tema.TXT);
            st.setLineSpacing(0, 1.5f);
            p.addView(st, marginAtas(8));
        } else {
            p.addView(teks(Bahasa.t("sumberPapanKosong"), 12.5f, false, Tema.SUB),
                    marginAtas(8));
        }

        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        baris.setGravity(Gravity.CENTER_VERTICAL);
        TextView impor = Tema.tombol(this, Bahasa.t("imporBerkas"), false);
        impor.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                i.putExtra(Intent.EXTRA_MIME_TYPES,
                        new String[]{"application/json", "text/json", "*/*"});
                try {
                    startActivityForResult(i, MINTA_IMPOR);
                } catch (Throwable t) {
                    android.widget.Toast.makeText(PengaturanActivity.this,
                            Bahasa.t("imporGagal"),
                            android.widget.Toast.LENGTH_SHORT).show();
                }
            }
        });
        baris.addView(impor);

        final int jumlah = DataPapan.jumlahKeputusan(this);
        TextView ekspor = Tema.tombol(this, Bahasa.t("eksporKeputusan"), false);
        ekspor.setEnabled(jumlah > 0);
        ekspor.setAlpha(jumlah > 0 ? 1f : 0.45f);
        ekspor.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent kirim = new Intent(Intent.ACTION_SEND);
                kirim.setType("application/json");
                kirim.putExtra(Intent.EXTRA_STREAM, PenyediaBerkas.URI_KEPUTUSAN);
                kirim.putExtra(Intent.EXTRA_SUBJECT, DataPapan.NAMA_KEPUTUSAN);
                kirim.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try {
                    startActivity(Intent.createChooser(kirim,
                            Bahasa.t("judulEkspor")));
                } catch (Throwable ignored) {
                }
            }
        });
        LinearLayout.LayoutParams lpE = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lpE.leftMargin = dp(8);
        baris.addView(ekspor, lpE);
        p.addView(baris, marginAtas(12));

        String info = jumlah > 0
                ? Bahasa.t("keputusanTercatatN")
                        .replace("{n}", String.valueOf(jumlah))
                : Bahasa.t("keputusanKosong");
        TextView ket = teks(info, 12.5f, false, Tema.SUB);
        ket.setLineSpacing(0, 1.5f);
        p.addView(ket, marginAtas(8));
        return p;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != MINTA_IMPOR || resultCode != RESULT_OK
                || data == null || data.getData() == null) return;
        DataPapan hasil = DataPapan.impor(this, data.getData());
        if (hasil == null) {
            android.widget.Toast.makeText(this, Bahasa.t("imporGagal"),
                    android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        int item = 0;
        for (DataPapan.Papan b : hasil.papan) {
            item += b.menunggu.size();
            for (DataPapan.Kelompok g : b.kelompok) item += g.items.size();
        }
        android.widget.Toast.makeText(this,
                Bahasa.t("imporBerhasil")
                        .replace("{papan}", String.valueOf(hasil.papan.size()))
                        .replace("{item}", String.valueOf(item)),
                android.widget.Toast.LENGTH_LONG).show();
        bangun();
    }

    /** Gulir ScrollView ke sebuah panel (pola gulirKeCatatan, digeneralisasi). */
    private void gulirKePanel(final View panel) {
        if (panel == null || gulirRef == null) return;
        gulirRef.post(new Runnable() {
            @Override
            public void run() {
                // Panel adalah keturunan isi; akumulasi getTop() sampai
                // anak langsung ScrollView untuk posisi gulir yang benar.
                int y = 0;
                View v = panel;
                while (v != null && v.getParent() instanceof View
                        && !(v.getParent() instanceof ScrollView)) {
                    y += v.getTop();
                    v = (View) v.getParent();
                }
                gulirRef.smoothScrollTo(0, Math.max(0, y - dp(8)));
            }
        });
    }

    // ---------- cek pembaruan ----------

    /**
     * Portir semantik lib/updater.js desktop: GET rilis terbaru repo
     * publik (tanpa kredensial, batas 8 detik), bandingkan versi dengan
     * normalisasi (buang "v" depan + sufiks "-...") per segmen angka.
     * Hasilnya hanya STATUS: terbaru / ada versi baru (+ tautan rilis) /
     * gagal cek. Tidak pernah mengunduh atau memasang apa pun.
     */
    private void cekPembaruan(final TextView tombolCek) {
        tombolCek.setEnabled(false);
        statusUpd.setVisibility(View.VISIBLE);
        statusUpd.setTextColor(Tema.SUB);
        statusUpd.setText(Bahasa.t("sedangMemeriksa"));
        tombolRilis.setVisibility(View.GONE);
        final Handler ui = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                String terbaru = ambilVersiTerbaru();
                final String hasil = terbaru;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        tombolCek.setEnabled(true);
                        if (hasil == null) {
                            statusUpd.setText(Bahasa.t("cekGagal"));
                            return;
                        }
                        int banding = bandingVersi(hasil, Versi.NAMA);
                        if (banding > 0) {
                            statusUpd.setText(Bahasa.t("adaBaru")
                                    .replace("{v}", hasil));
                            tombolRilis.setVisibility(View.VISIBLE);
                        } else {
                            statusUpd.setText(Bahasa.t("sudahTerbaru")
                                    .replace("{v}", Versi.NAMA));
                        }
                    }
                });
            }
        }, "cek-pembaruan").start();
    }

    /** Ambil tag_name rilis terbaru dari API publik GitHub; null bila gagal. */
    private static String ambilVersiTerbaru() {
        HttpURLConnection c = null;
        try {
            URL u = new URL("https://api.github.com/repos/" + REPO
                    + "/releases/latest");
            c = (HttpURLConnection) u.openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("Accept", "application/vnd.github+json");
            c.setRequestProperty("User-Agent", "MuseHub-Android");
            if (c.getResponseCode() != 200) return null;
            InputStream in = c.getInputStream();
            BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String baris;
            while ((baris = r.readLine()) != null) sb.append(baris);
            r.close();
            String tag = new JSONObject(sb.toString()).optString("tag_name", "");
            String v = normalisasi(tag);
            return v.isEmpty() ? null : v;
        } catch (Throwable t) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** normalizeVersion desktop: buang "v" depan dan sufiks setelah "-". */
    static String normalisasi(String v) {
        if (v == null) return "";
        String s = v.trim();
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
        int strip = s.indexOf('-');
        if (strip >= 0) s = s.substring(0, strip);
        return s.trim();
    }

    /** compareVersions desktop: banding segmen angka; >0 bila a lebih baru. */
    static int bandingVersi(String a, String b) {
        String[] pa = normalisasi(a).split("\\.");
        String[] pb = normalisasi(b).split("\\.");
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int x = i < pa.length ? angka(pa[i]) : 0;
            int y = i < pb.length ? angka(pb[i]) : 0;
            if (x != y) return x > y ? 1 : -1;
        }
        return 0;
    }

    private static int angka(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9]", ""));
        } catch (Throwable t) {
            return 0;
        }
    }

    // ---------- util ----------

    private void gulirKeCatatan() {
        if (panelCatatanRef != null && gulirRef != null) {
            // Panel adalah anak langsung dari isi (satu-satunya anak
            // ScrollView) — getTop() panel = posisi gulir tujuannya.
            final int y = Math.max(0, panelCatatanRef.getTop() - dp(8));
            gulirRef.post(new Runnable() {
                @Override
                public void run() {
                    gulirRef.smoothScrollTo(0, y);
                }
            });
        }
    }

    private void bukaUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable ignored) {
        }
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
