package id.gegevision.musehub;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Set;

/**
 * Layar Papan Kerja + Daftar Skill (v1.6.0) — portir renderer
 * generik desktop (index.html renderStock/renderSkills v1.7) ke
 * Android. Papan apa pun dari payload `hub-data.json` dirender dari
 * datanya sendiri: kepala (ikon + nama + sub + cap "diperbarui"),
 * chip ringkasan, seksi menunggu dengan tombol keputusan yang
 * dikonfigurasi data, kelompok (layout `chips` / `rows`), catatan
 * kaki. Item terkunci: semua tombol mati (ditegakkan lagi di
 * DataPapan.catat). Keputusan yang sudah tercatat tampil sebagai
 * "Tercatat — menunggu sinkron", persis desktop.
 *
 * Daftar Skill membaca bidang `skills` payload yang sama: ringkasan
 * total, kartu per kelompok (ikon set yang sama), 8 nama pertama +
 * "+N lagi" — persis renderSkills desktop (desktop tidak punya
 * kotak pencarian di panel ini, jadi di sini pun tidak dikarang).
 *
 * Tanpa berkas data: panel penjelasan + tombol ke Pengaturan →
 * Sumber Data Papan — tidak ada layar kosong yang membingungkan.
 */
public class PapanActivity extends Activity {

    public static final String EXTRA_PAPAN = "papan";
    public static final String EXTRA_MODE = "mode";
    public static final String MODE_PAPAN = "papan";
    public static final String MODE_SKILL = "skill";

    private String mode = MODE_PAPAN;
    private String idPapan = "";
    private String tandaData = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Tema.muat(this);
        mode = getIntent() != null
                ? getIntent().getStringExtra(EXTRA_MODE) : null;
        if (mode == null) mode = MODE_PAPAN;
        idPapan = getIntent() != null
                ? getIntent().getStringExtra(EXTRA_PAPAN) : null;
        if (idPapan == null) idPapan = "";
        bangun();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Data bisa berubah dari Pengaturan (impor) selama layar ini hidup.
        if (!tandaData().equals(tandaData)) bangun();
    }

    private String tandaData() {
        java.io.File d = DataPapan.berkasData(this);
        return (d.isFile() ? d.lastModified() + ":" + d.length() : "-")
                + "/" + DataPapan.jumlahKeputusan(this)
                + "/" + Tema.tandaMode();
    }

    // ---------- kerangka ----------

    private void bangun() {
        Tema.muat(this);
        Tema.aturBar(this, Tema.BG);
        tandaData = tandaData();

        ScrollView gulir = new ScrollView(this);
        gulir.setBackgroundColor(Tema.BG);
        gulir.setFillViewport(true);
        LinearLayout akar = new LinearLayout(this);
        akar.setOrientation(LinearLayout.VERTICAL);
        gulir.addView(akar, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        DataPapan data = DataPapan.muat(this);
        DataPapan.Papan papan = null;
        if (data != null && !data.papan.isEmpty()) {
            papan = data.papan.get(0);
            for (DataPapan.Papan p : data.papan) {
                if (p.id.equals(idPapan)) { papan = p; break; }
            }
        }

        String judulBar = MODE_SKILL.equals(mode)
                ? Bahasa.t("daftarSkill")
                : (papan != null ? papan.nama() : Bahasa.t("papanKerjaPolos"));
        akar.addView(barAtas(judulBar), new LinearLayout.LayoutParams(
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

        if (MODE_SKILL.equals(mode)) {
            renderSkill(isi, data);
        } else if (data == null || papan == null) {
            renderKosong(isi, Bahasa.t("papanBelumJudul"),
                    Bahasa.t("papanBelumIsi"));
        } else {
            renderPapan(isi, data, papan);
        }
        setContentView(gulir);
    }

    /** Bilah atas pola Pengaturan: kembali + merek + judul + Segarkan. */
    private View barAtas(String judul) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), 0, dp(12), 0);
        bar.setBackgroundColor(Tema.PANEL);

        TextView kembali = Tema.tombolKecil(this, "← " + Bahasa.t("kembali"));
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

        TextView nama = teks("Muse Hub — " + judul, 14.5f, true, Tema.TXT);
        nama.setSingleLine(true);
        nama.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lpNama = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpNama.leftMargin = dp(9);
        bar.addView(nama, lpNama);

        TextView segar = Tema.tombolKecil(this, Bahasa.t("segarkan"));
        segar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bangun();
            }
        });
        LinearLayout.LayoutParams lpS = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(30));
        lpS.leftMargin = dp(8);
        bar.addView(segar, lpS);
        return bar;
    }

    // ---------- keadaan tanpa data ----------

    private void renderKosong(LinearLayout isi, String judul, String badan) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Tema.latarPanel(this, 14));
        panel.setPadding(dp(18), dp(22), dp(18), dp(22));
        panel.addView(teks(judul, 16, true, Tema.TXT));
        TextView p = teks(badan, 13.5f, false, Tema.SUB);
        p.setLineSpacing(0, 1.6f);
        panel.addView(p, marginAtas(6));
        TextView buka = Tema.tombol(this, Bahasa.t("keSumberPapan"), true);
        buka.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(PapanActivity.this, PengaturanActivity.class);
                i.putExtra(PengaturanActivity.EXTRA_GULIR,
                        PengaturanActivity.GULIR_SUMBER_PAPAN);
                startActivity(i);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        panel.addView(buka, lp);
        isi.addView(panel);
    }

    // ---------- papan ----------

    private void renderPapan(LinearLayout isi, DataPapan data,
                             final DataPapan.Papan papan) {
        Set<String> tercatat = DataPapan.tercatat(this);

        // Kepala: mark aksen + nama + sub (+ cap diperbarui).
        LinearLayout kepala = new LinearLayout(this);
        kepala.setOrientation(LinearLayout.HORIZONTAL);
        kepala.setGravity(Gravity.CENTER_VERTICAL);
        View mark = kotakIkon(papan.ikon, 40, 24, Tema.ACCENT, Color.WHITE);
        kepala.addView(mark, new LinearLayout.LayoutParams(dp(40), dp(40)));
        LinearLayout teksKepala = new LinearLayout(this);
        teksKepala.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lpK = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpK.leftMargin = dp(12);
        teksKepala.addView(teks(papan.nama(), 21, true, Tema.TXT));
        String sub = papan.sub();
        String perbarui = DataPapan.labelDiperbarui(data.dieksporPada);
        if (!perbarui.isEmpty()) {
            sub = sub.isEmpty() ? perbarui : sub + " · " + perbarui;
        }
        if (!sub.isEmpty()) {
            TextView s = teks(sub, 13, false, Tema.SUB);
            s.setLineSpacing(0, 1.35f);
            teksKepala.addView(s, marginAtas(2));
        }
        kepala.addView(teksKepala, lpK);
        isi.addView(kepala);

        // Chip ringkasan: kisi 2 kolom (desktop: sebaris flex).
        if (!papan.ringkasan.isEmpty()) {
            LinearLayout kisi = new LinearLayout(this);
            kisi.setOrientation(LinearLayout.VERTICAL);
            for (int i = 0; i < papan.ringkasan.size(); i += 2) {
                LinearLayout baris = new LinearLayout(this);
                baris.setOrientation(LinearLayout.HORIZONTAL);
                baris.addView(kartuRingkasan(papan.ringkasan.get(i)),
                        new LinearLayout.LayoutParams(
                                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                if (i + 1 < papan.ringkasan.size()) {
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    lp.leftMargin = dp(10);
                    baris.addView(kartuRingkasan(papan.ringkasan.get(i + 1)), lp);
                }
                kisi.addView(baris, i == 0 ? marginAtas(0) : marginAtas(10));
            }
            isi.addView(kisi, marginAtas(16));
        }

        // Seksi menunggu.
        if (!papan.menungguJudul().isEmpty()) {
            isi.addView(labelSeksi(papan.menungguJudul(),
                    Bahasa.t("papanButuh"), false), marginAtas(18));
        }
        if (papan.menunggu.isEmpty()) {
            if (!papan.menungguKosong().isEmpty()) {
                TextView n = teks(papan.menungguKosong(), 12, false, Tema.SUB);
                n.setLineSpacing(0, 1.55f);
                isi.addView(n, marginAtas(2));
            }
        } else {
            boolean pertama = true;
            for (final DataPapan.Item item : papan.menunggu) {
                isi.addView(kartuMenunggu(papan, item, tercatat),
                        marginAtas(pertama ? 2 : 12));
                pertama = false;
            }
        }

        // Kelompok.
        if (!papan.kelompokJudul().isEmpty()) {
            isi.addView(labelSeksi(papan.kelompokJudul(),
                    papan.kelompokSub(), true), marginAtas(18));
        }
        for (DataPapan.Kelompok g : papan.kelompok) {
            if (!"chips".equals(g.layout)) {
                isi.addView(labelSeksi(g.judul(), g.sub(), true), marginAtas(18));
            }
            LinearLayout chans = new LinearLayout(this);
            chans.setOrientation(LinearLayout.VERTICAL);
            if ("chips".equals(g.layout)) {
                chans.addView(barisChannel(g), marginAtas(2));
            } else {
                boolean pertama = true;
                for (DataPapan.Item item : g.items) {
                    chans.addView(barisItem(item), marginAtas(pertama ? 2 : 6));
                    pertama = false;
                }
            }
            isi.addView(chans);
        }

        if (!papan.kaki().isEmpty()) {
            TextView kaki = teks(papan.kaki(), 12, false, Tema.SUB);
            kaki.setLineSpacing(0, 1.55f);
            isi.addView(kaki, marginAtas(18));
        }
    }

    private View kartuRingkasan(DataPapan.ChipRingkasan c) {
        LinearLayout kartu = new LinearLayout(this);
        kartu.setOrientation(LinearLayout.HORIZONTAL);
        kartu.setGravity(Gravity.CENTER_VERTICAL);
        kartu.setBackground(Tema.latarPanel(this, 12));
        kartu.setPadding(dp(14), dp(11), dp(14), dp(11));
        TextView angka = teks(String.valueOf(c.nilai), 22, true, warnaTone(c.tone));
        kartu.addView(angka);
        TextView label = teks(c.label(), 13, false, Tema.SUB);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(9);
        kartu.addView(label, lp);
        return kartu;
    }

    private int warnaTone(String tone) {
        if ("blue".equals(tone)) return Tema.ACCENT;
        if ("green".equals(tone)) return 0xFF3FB950;
        if ("amber".equals(tone)) return 0xFFE8B93E;
        if ("red".equals(tone)) return 0xFFFF7B72;
        return Tema.TXT;
    }

    /** Label seksi ala .seclbl desktop: judul tebal + "— sub" redup. */
    private View labelSeksi(String judul, String sub, boolean polos) {
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        baris.setGravity(Gravity.CENTER_VERTICAL);
        TextView b = teks(judul, 13, true,
                polos ? Tema.TXT : 0xFFE8B93E);
        baris.addView(b);
        if (sub != null && !sub.isEmpty()) {
            TextView s = teks("— " + sub, 12, false, Tema.SUB);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = dp(8);
            baris.addView(s, lp);
        }
        return baris;
    }

    private View kartuMenunggu(final DataPapan.Papan papan,
                               final DataPapan.Item item,
                               Set<String> tercatat) {
        LinearLayout kartu = new LinearLayout(this);
        kartu.setOrientation(LinearLayout.HORIZONTAL);
        kartu.setBackground(Tema.latarPanel(this, 14));
        if (item.terkunci) {
            View strip = new View(this);
            GradientDrawable d = new GradientDrawable();
            d.setColor(Tema.DANGER);
            d.setCornerRadii(new float[]{dp(14), dp(14), 0, 0, 0, 0, dp(14), dp(14)});
            strip.setBackground(d);
            kartu.addView(strip, new LinearLayout.LayoutParams(
                    dp(4), ViewGroup.LayoutParams.MATCH_PARENT));
        }
        LinearLayout dalam = new LinearLayout(this);
        dalam.setOrientation(LinearLayout.VERTICAL);
        dalam.setPadding(dp(16), dp(14), dp(16), dp(13));
        kartu.addView(dalam, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (!item.tags.isEmpty()) {
            AlirLayout deret = new AlirLayout(this, 6, 6);
            for (DataPapan.Tag t : item.tags) {
                String label = t.label();
                if (label.isEmpty()) continue;
                TextView chip = new TextView(this);
                chip.setText(label.toUpperCase(java.util.Locale.US));
                chip.setTextSize(11);
                chip.setTypeface(chip.getTypeface(), Typeface.BOLD);
                chip.setTextColor("red".equals(t.tone) ? 0xFFFF7B72 : Tema.ACCENT);
                chip.setBackground(latarChip(Tema.PANEL2, true));
                chip.setPadding(dp(8), dp(3), dp(8), dp(3));
                deret.addView(chip);
            }
            if (deret.getChildCount() > 0) dalam.addView(deret);
        }

        TextView judul = teks(item.judul(), 16, true, Tema.TXT);
        dalam.addView(judul, marginAtas(item.tags.isEmpty() ? 0 : 8));

        if (!item.detail().isEmpty()) {
            TextView det = teks(item.detail(), 12.5f, false, Tema.SUB);
            det.setLineSpacing(0, 1.45f);
            dalam.addView(det, marginAtas(4));
        }
        if (item.terkunci && !item.catatanKunci().isEmpty()) {
            TextView kunci = teks(item.catatanKunci(), 12.5f, false, 0xFFFF7B72);
            kunci.setLineSpacing(0, 1.45f);
            dalam.addView(kunci, marginAtas(4));
        }

        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        baris.setGravity(Gravity.CENTER_VERTICAL);
        if (tercatat.contains(papan.id + ":" + item.id)) {
            TextView rec = teks(Bahasa.t("papanTercatat"), 12, true, 0xFF3FB950);
            baris.addView(rec);
        } else {
            boolean pertama = true;
            for (final DataPapan.Aksi aksi : papan.keputusan) {
                TextView b = tombolKeputusan(aksi.label(), pertama);
                if (item.terkunci) {
                    b.setEnabled(false);
                    b.setAlpha(0.45f);
                } else {
                    b.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            if (DataPapan.catat(PapanActivity.this,
                                    papan, item, aksi.id)) {
                                bangun();
                            } else {
                                Toast.makeText(PapanActivity.this,
                                        Bahasa.t("keputusanGagal"),
                                        Toast.LENGTH_SHORT).show();
                            }
                        }
                    });
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                if (!pertama) lp.leftMargin = dp(8);
                baris.addView(b, lp);
                pertama = false;
            }
        }
        dalam.addView(baris, marginAtas(12));
        return kartu;
    }

    /** Tombol keputusan ala .abtn desktop: pertama aksen (.go), sisanya panel2. */
    private TextView tombolKeputusan(String label, boolean utama) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextSize(13);
        b.setTypeface(b.getTypeface(), Typeface.BOLD);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(16), dp(7), dp(16), dp(7));
        if (utama) {
            b.setTextColor(Color.WHITE);
            b.setBackground(Tema.latarTombolUtama(this));
        } else {
            b.setTextColor(Tema.TXT);
            GradientDrawable d = new GradientDrawable();
            d.setColor(Tema.PANEL2);
            d.setCornerRadius(dp(9));
            d.setStroke(Math.max(1, dp(1)), Tema.LINE);
            b.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(Tema.LINE), d, null));
        }
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    /** Baris kelompok layout chips (pola stok per channel desktop). */
    private View barisChannel(DataPapan.Kelompok g) {
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.VERTICAL);
        baris.setBackground(Tema.latarPanel(this, 12));
        baris.setPadding(dp(14), dp(8), dp(14), dp(8));
        baris.addView(teks(g.judul(), 14, true, Tema.TXT));
        if (!g.sub().isEmpty()) {
            baris.addView(teks(g.sub(), 11, false, Tema.SUB), marginAtas(1));
        }
        AlirLayout deret = new AlirLayout(this, 8, 8);
        if (g.items.isEmpty()) {
            deret.addView(teks(Bahasa.t("saluranKosong"), 12.5f, false, Tema.SUB));
        } else {
            for (DataPapan.Item item : g.items) deret.addView(chipVideo(item));
        }
        baris.addView(deret, marginAtas(8));
        return baris;
    }

    /** Chip video ala .vid desktop: judul + chip slot (polos) + pil status. */
    private View chipVideo(DataPapan.Item item) {
        LinearLayout chip = new LinearLayout(this);
        chip.setOrientation(LinearLayout.HORIZONTAL);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setBackground(latarChip(Tema.PANEL2, true));
        chip.setPadding(dp(10), dp(6), dp(10), dp(6));
        TextView judul = teks(item.judul(), 12.5f, false, Tema.TXT);
        judul.setSingleLine(true);
        judul.setEllipsize(TextUtils.TruncateAt.END);
        judul.setMaxWidth(dp(200));
        chip.addView(judul);
        for (DataPapan.Chip c : item.chips) {
            String label = c.label();
            if (label.isEmpty()) continue;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = dp(8);
            if ("slot".equals(c.tone)) {
                chip.addView(teks(label, 11.5f, false, Tema.SUB), lp);
            } else {
                chip.addView(pil(c), lp);
            }
        }
        return chip;
    }

    /** Baris kelompok layout rows (pola Microstock desktop). */
    private View barisItem(DataPapan.Item item) {
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.VERTICAL);
        baris.setBackground(Tema.latarPanel(this, 12));
        baris.setPadding(dp(14), dp(8), dp(14), dp(8));
        baris.addView(teks(item.judul(), 14, true, Tema.TXT));
        if (!item.detail().isEmpty()) {
            baris.addView(teks(item.detail(), 11, false, Tema.SUB), marginAtas(1));
        }
        if (!item.chips.isEmpty()) {
            AlirLayout deret = new AlirLayout(this, 8, 6);
            for (DataPapan.Chip c : item.chips) {
                if (c.label().isEmpty()) continue;
                deret.addView(pil(c));
            }
            if (deret.getChildCount() > 0) baris.addView(deret, marginAtas(6));
        }
        return baris;
    }

    /** Pil status ala .pill desktop — pasangan warna per tone dari CSS. */
    private TextView pil(DataPapan.Chip c) {
        TextView p = new TextView(this);
        p.setText(c.label());
        p.setTextSize(10.5f);
        p.setTypeface(p.getTypeface(), Typeface.BOLD);
        p.setPadding(dp(8), dp(2), dp(8), dp(2));
        p.setSingleLine(true);
        int fg;
        int bg;
        boolean garis = false;
        switch (c.tone == null ? "" : c.tone) {
            case "siap": fg = Tema.ACCENT; bg = Tema.PANEL; garis = true; break;
            case "jadwal": fg = 0xFFC9A7EB; bg = 0xFF33244A; break;
            case "tahan": fg = 0xFFFFB4AE; bg = 0xFF472426; break;
            case "produksi": fg = 0xFFE8B93E; bg = 0xFF3A3117; break;
            case "gen": fg = 0xFF7DB4FF; bg = 0xFF1D2C47; break;
            case "trace": fg = 0xFFE8B93E; bg = 0xFF3A2F10; break;
            case "qc": fg = 0xFF4DD0C4; bg = 0xFF123A36; break;
            case "up": fg = 0xFF7EE2A0; bg = 0xFF1D3A28; break;
            case "raw": fg = Tema.SUB; bg = Tema.PANEL; garis = true; break;
            default: fg = Tema.SUB; bg = Tema.PANEL2; break;
        }
        p.setTextColor(fg);
        GradientDrawable d = new GradientDrawable();
        d.setColor(bg);
        d.setCornerRadius(dp(8));
        if (garis) d.setStroke(Math.max(1, dp(1)), Tema.LINE);
        p.setBackground(d);
        return p;
    }

    private GradientDrawable latarChip(int warna, boolean garis) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(warna);
        d.setCornerRadius(dp(9));
        if (garis) d.setStroke(Math.max(1, dp(1)), Tema.LINE);
        return d;
    }

    /** Kotak ikon: latar + IkonPapan di tengah. */
    private View kotakIkon(String ikon, int ukuranDp, int ikonDp,
                           int warnaLatar, int warnaIkon) {
        LinearLayout kotak = new LinearLayout(this);
        kotak.setGravity(Gravity.CENTER);
        GradientDrawable d = new GradientDrawable();
        d.setColor(warnaLatar);
        d.setCornerRadius(dp(11));
        kotak.setBackground(d);
        IkonPapan iv = new IkonPapan(this, ikon, warnaIkon);
        kotak.addView(iv, new LinearLayout.LayoutParams(dp(ikonDp), dp(ikonDp)));
        return kotak;
    }

    // ---------- Daftar Skill ----------

    private void renderSkill(LinearLayout isi, DataPapan data) {
        LinearLayout kepala = new LinearLayout(this);
        kepala.setOrientation(LinearLayout.HORIZONTAL);
        kepala.setGravity(Gravity.CENTER_VERTICAL);
        kepala.addView(kotakIkon("layers", 40, 24, Tema.ACCENT, Color.WHITE),
                new LinearLayout.LayoutParams(dp(40), dp(40)));
        LinearLayout teksKepala = new LinearLayout(this);
        teksKepala.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lpK = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpK.leftMargin = dp(12);
        teksKepala.addView(teks(Bahasa.t("daftarSkill"), 21, true, Tema.TXT));
        TextView s = teks(Bahasa.t("skillSub"), 13, false, Tema.SUB);
        s.setLineSpacing(0, 1.35f);
        teksKepala.addView(s, marginAtas(2));
        kepala.addView(teksKepala, lpK);
        isi.addView(kepala);

        if (data == null || data.skill == null) {
            LinearLayout panel = new LinearLayout(this);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setBackground(Tema.latarPanel(this, 14));
            panel.setPadding(dp(18), dp(22), dp(18), dp(22));
            panel.addView(teks(Bahasa.t("skillBelumJudul"), 16, true, Tema.TXT));
            TextView p = teks(Bahasa.t("papanBelumIsi"), 13.5f, false, Tema.SUB);
            p.setLineSpacing(0, 1.6f);
            panel.addView(p, marginAtas(6));
            isi.addView(panel, marginAtas(16));
            return;
        }

        DataPapan.PanelSkill sk = data.skill;
        LinearLayout ringkas = new LinearLayout(this);
        ringkas.setOrientation(LinearLayout.VERTICAL);
        ringkas.setBackground(Tema.latarPanel(this, 12));
        ringkas.setPadding(dp(16), dp(13), dp(16), dp(13));
        LinearLayout barisAngka = new LinearLayout(this);
        barisAngka.setOrientation(LinearLayout.HORIZONTAL);
        barisAngka.setGravity(Gravity.CENTER_VERTICAL);
        barisAngka.addView(teks(sk.total + "+", 20, true, Tema.ACCENT));
        TextView span = teks(Bahasa.t("skillTotalTeks")
                        .replace("{groups}", String.valueOf(sk.grup.size())),
                13.5f, false, Tema.SUB);
        LinearLayout.LayoutParams lpSpan = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lpSpan.leftMargin = dp(14);
        barisAngka.addView(span, lpSpan);
        ringkas.addView(barisAngka);
        TextView aturan = teks(Bahasa.t("skillAturan"), 12.5f, false, Tema.SUB);
        aturan.setLineSpacing(0, 1.5f);
        ringkas.addView(aturan, marginAtas(6));
        isi.addView(ringkas, marginAtas(16));

        boolean pertama = true;
        for (DataPapan.GrupSkill g : sk.grup) {
            isi.addView(kartuGrupSkill(g), marginAtas(pertama ? 14 : 12));
            pertama = false;
        }

        TextView kaki = teks(Bahasa.t("skillKaki"), 12, false, Tema.SUB);
        kaki.setLineSpacing(0, 1.55f);
        isi.addView(kaki, marginAtas(18));
    }

    private View kartuGrupSkill(DataPapan.GrupSkill g) {
        LinearLayout kartu = new LinearLayout(this);
        kartu.setOrientation(LinearLayout.VERTICAL);
        kartu.setBackground(Tema.latarPanel(this, 14));
        kartu.setPadding(dp(17), dp(15), dp(17), dp(14));

        LinearLayout atas = new LinearLayout(this);
        atas.setOrientation(LinearLayout.HORIZONTAL);
        atas.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout kotak = new LinearLayout(this);
        kotak.setGravity(Gravity.CENTER);
        kotak.setBackground(latarChip(Tema.PANEL2, false));
        kotak.addView(new IkonPapan(this, ikonGrupSkill(g.id), Tema.TXT),
                new LinearLayout.LayoutParams(dp(17), dp(17)));
        atas.addView(kotak, new LinearLayout.LayoutParams(dp(30), dp(30)));
        TextView nama = teks(g.nama(), 15.5f, true, Tema.TXT);
        LinearLayout.LayoutParams lpN = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpN.leftMargin = dp(9);
        atas.addView(nama, lpN);
        TextView cnt = new TextView(this);
        cnt.setText(Bahasa.t("skillJumlah").replace("{n}", String.valueOf(g.jumlah)));
        cnt.setTextSize(12);
        cnt.setTypeface(cnt.getTypeface(), Typeface.BOLD);
        cnt.setTextColor(Tema.ACCENT);
        cnt.setBackground(latarChip(Tema.PANEL2, true));
        cnt.setPadding(dp(9), dp(3), dp(9), dp(3));
        atas.addView(cnt);
        kartu.addView(atas);

        if (!g.desk().isEmpty()) {
            TextView desk = teks(g.desk(), 12.5f, false, Tema.SUB);
            desk.setLineSpacing(0, 1.45f);
            kartu.addView(desk, marginAtas(6));
        }

        AlirLayout deret = new AlirLayout(this, 6, 6);
        int tampil = Math.min(8, g.nama.size());
        for (int i = 0; i < tampil; i++) {
            TextView chip = new TextView(this);
            chip.setText(g.nama.get(i));
            chip.setTextSize(11.5f);
            chip.setTypeface(Typeface.MONOSPACE);
            chip.setTextColor(Tema.TXT);
            chip.setBackground(latarChip(Tema.PANEL2, true));
            chip.setPadding(dp(9), dp(4), dp(9), dp(4));
            chip.setSingleLine(true);
            deret.addView(chip);
        }
        if (g.nama.size() > tampil) {
            TextView lagi = new TextView(this);
            lagi.setText(Bahasa.t("skillLagi")
                    .replace("{n}", String.valueOf(g.nama.size() - tampil)));
            lagi.setTextSize(11.5f);
            lagi.setTextColor(Tema.SUB);
            lagi.setBackground(latarChip(Tema.PANEL2, true));
            lagi.setPadding(dp(9), dp(4), dp(9), dp(4));
            deret.addView(lagi);
        }
        if (deret.getChildCount() > 0) kartu.addView(deret, marginAtas(11));
        return kartu;
    }

    private static String ikonGrupSkill(String id) {
        if ("video".equals(id)) return "film";
        if ("microstock".equals(id)) return "image";
        if ("penerbitan".equals(id)) return "book";
        if ("trading".equals(id)) return "chart";
        return "layers";
    }

    // ---------- util ----------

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
