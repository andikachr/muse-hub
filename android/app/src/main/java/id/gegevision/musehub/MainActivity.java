package id.gegevision.musehub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

/**
 * Beranda Muse Hub — komposisi mengikuti Beranda DESKTOP (index.html
 * #homePage): baris merek (mark kucing + nama), baris judul "Beranda" +
 * tombol utama "+ Tambah akun" rata kanan, subnote, seksi "Pilih Akun"
 * berisi kartu akun, panel disclaimer, footer. Warna/tipografi persis
 * token desktop — lihat DESAIN-DESKTOP.md.
 *
 * Roster adalah data lokal (Roster.java), bukan daftar bawaan — aplikasi
 * tidak membawa nama akun apa pun.
 *
 * v1.3.0: status + kuota di kartu berasal dari LAPORAN PROSES AKUN itu
 * sendiri (berkas StatusAkun — proses akun memprobe sesinya dari dalam
 * dan menulis hasilnya; Beranda hanya membaca). Vonis titik dihitung
 * StatusAkun.vonis dengan aturan kejujuran: hijau tidak pernah keluar
 * dari laporan basi. Beranda menyegarkan diri berkala selama tampak
 * (hanya membangun ulang bila ada berkas status yang berubah).
 */
public class MainActivity extends Activity {

    private Roster roster;

    private final Handler handlerBeranda = new Handler(Looper.getMainLooper());
    private String tandaStatus = "";

    private final Runnable segarBerkala = new Runnable() {
        @Override
        public void run() {
            if (!tandaSemuaStatus().equals(tandaStatus)) {
                bangunUlang();
            }
            handlerBeranda.postDelayed(this, 30_000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Tema.muat(this);
        Tema.aturBar(this, Tema.BG);
        bangunUlang();
    }

    @Override
    protected void onResume() {
        super.onResume();
        bangunUlang();
        handlerBeranda.removeCallbacks(segarBerkala);
        handlerBeranda.postDelayed(segarBerkala, 30_000L);
    }

    @Override
    protected void onPause() {
        handlerBeranda.removeCallbacks(segarBerkala);
        super.onPause();
    }

    /** Tanda tangan keadaan semua berkas status — untuk tahu kapan
     *  tampilan Beranda benar-benar perlu dibangun ulang. */
    private String tandaSemuaStatus() {
        StringBuilder sb = new StringBuilder();
        // Data papan ikut ditandatangani: impor berkas / keputusan baru
        // di PapanActivity harus menyegarkan kartu + lencana Beranda.
        java.io.File berkasPapan = DataPapan.berkasData(this);
        sb.append("papan:").append(berkasPapan.isFile()
                ? berkasPapan.lastModified() + ":" + berkasPapan.length() : "-")
                .append('/').append(DataPapan.jumlahKeputusan(this)).append(';');
        if (roster != null) {
            for (Roster.Entri e : roster.daftar) {
                StatusAkun.Laporan l = StatusAkun.baca(this, e.slot);
                sb.append(e.slot).append(':').append(l.ts).append(':')
                        .append(l.login).append(':')
                        .append(l.kuota != null
                                ? (l.kuota.fetchedAt + (l.kuota.stale ? "s" : ""))
                                : "-")
                        .append(';');
            }
        }
        return sb.toString();
    }

    private void bangunUlang() {
        // Tema/bahasa bisa berubah dari Pengaturan selama Beranda hidup.
        Tema.muat(this);
        Tema.aturBar(this, Tema.BG);
        roster = Roster.muat(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Tema.BG);

        LinearLayout kolom = new LinearLayout(this);
        kolom.setOrientation(LinearLayout.VERTICAL);
        // Padding halaman desktop 20px 26px 28px; di HP dipadatkan 20dp sisi.
        kolom.setPadding(dp(20), dp(16), dp(20), dp(28));
        scroll.addView(kolom);

        kolom.addView(barisMerek());

        // Baris judul (.crumb): h1 21sp/700 + tombol utama rata kanan.
        LinearLayout crumb = new LinearLayout(this);
        crumb.setOrientation(LinearLayout.HORIZONTAL);
        crumb.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lpCrumb = marginAtas(14);
        kolom.addView(crumb, lpCrumb);

        TextView judul = new TextView(this);
        judul.setText(Bahasa.t("beranda"));
        judul.setTextColor(Tema.TXT);
        judul.setTextSize(21);
        judul.setTypeface(judul.getTypeface(), android.graphics.Typeface.BOLD);
        crumb.addView(judul, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tambah = Tema.tombol(this, Bahasa.t("tambahAkun"), true);
        tambah.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialogTambah();
            }
        });
        crumb.addView(tambah);

        // Subnote desktop: 13sp --sub, line-height 1.55.
        TextView sub = new TextView(this);
        sub.setText(Bahasa.t("subnote"));
        sub.setTextColor(Tema.SUB);
        sub.setTextSize(13);
        sub.setLineSpacing(0, 1.55f);
        kolom.addView(sub, marginAtas(6));

        // Pintu Ruang Obrolan (v1.4.0): satu ruang bersama semua akun di
        // perangkat ini; lencana bel menunggu dihitung dari berkas bel.
        int belMenunggu = RuangObrolan.totalBelTertunda(this, roster.daftar);
        TextView ruang = Tema.tombol(this, belMenunggu > 0
                ? Bahasa.t("ruangObrolan") + " · " + Bahasa.t("belMenunggu")
                        .replace("{n}", String.valueOf(belMenunggu))
                : Bahasa.t("ruangObrolan"), false);
        ruang.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, RuangActivity.class));
            }
        });
        LinearLayout.LayoutParams lpRuang = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpRuang.topMargin = dp(14);
        kolom.addView(ruang, lpRuang);

        // Seksi PAPAN KERJA (v1.6.0) — padanan seksi papan di sidebar
        // desktop: satu kartu per papan dari data hub-data.json (nama +
        // ikon dari data, lencana merah = item menunggu yang belum
        // diputus), lalu kartu Daftar Skill. Tanpa berkas data, desktop
        // menampilkan papan Stok Konten bawaan — di sini pun begitu,
        // dan halamannya menjelaskan cara mengimpor datanya.
        kolom.addView(seksiPapan(), marginAtas(18));

        if (roster.daftar.isEmpty()) {
            kolom.addView(panelKosong(), marginAtas(16));
        } else {
            TextView seksi = new TextView(this);
            seksi.setText(Bahasa.t("pilihAkun"));
            seksi.setTextColor(Tema.TXT);
            seksi.setTextSize(16);
            seksi.setTypeface(seksi.getTypeface(), android.graphics.Typeface.BOLD);
            kolom.addView(seksi, marginAtas(16));

            boolean pertama = true;
            for (final Roster.Entri e : roster.daftar) {
                LinearLayout.LayoutParams lp = marginAtas(pertama ? 12 : 12);
                kolom.addView(buatKartu(e), lp);
                pertama = false;
            }

            TextView kaki = new TextView(this);
            kaki.setText(Bahasa.t("kapasitas")
                    .replace("{maks}", String.valueOf(Slot.MAKS)));
            kaki.setTextColor(Tema.MUT);
            kaki.setTextSize(12);
            kolom.addView(kaki, marginAtas(12));
        }

        kolom.addView(panelDisclaimer());

        TextView footer = new TextView(this);
        footer.setText("Muse Hub v" + Versi.NAMA + " · © 2026 Pican Dev by GegeVision");
        footer.setTextColor(Tema.MUT);
        footer.setTextSize(12);
        footer.setGravity(Gravity.CENTER);
        kolom.addView(footer, marginAtas(20));

        setContentView(scroll);
        tandaStatus = tandaSemuaStatus();
    }

    /**
     * Seksi PAPAN KERJA Beranda: label seksi + kartu papan dari data
     * (atau kartu bawaan Stok Konten bila data belum ada, meniru
     * renderBoardNav desktop) + kartu Daftar Skill.
     */
    private View seksiPapan() {
        LinearLayout seksi = new LinearLayout(this);
        seksi.setOrientation(LinearLayout.VERTICAL);

        TextView label = new TextView(this);
        label.setText(Bahasa.t("papanKerja"));
        label.setTextColor(Tema.MUT);
        label.setTextSize(12);
        label.setLetterSpacing(0.07f);
        seksi.addView(label);

        DataPapan data = DataPapan.muat(this);
        java.util.Set<String> tercatat = DataPapan.tercatat(this);
        if (data != null && !data.papan.isEmpty()) {
            boolean pertama = true;
            for (final DataPapan.Papan p : data.papan) {
                int belum = DataPapan.menungguBelumDiputus(p, tercatat);
                View kartu = kartuPapan(p.ikon, p.nama(), belum,
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                Intent i = new Intent(MainActivity.this,
                                        PapanActivity.class);
                                i.putExtra(PapanActivity.EXTRA_MODE,
                                        PapanActivity.MODE_PAPAN);
                                i.putExtra(PapanActivity.EXTRA_PAPAN, p.id);
                                startActivity(i);
                            }
                        });
                seksi.addView(kartu, marginAtas(pertama ? 8 : 10));
                pertama = false;
            }
        } else {
            View kartu = kartuPapan("film", Bahasa.t("stokKonten"), 0,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            Intent i = new Intent(MainActivity.this,
                                    PapanActivity.class);
                            i.putExtra(PapanActivity.EXTRA_MODE,
                                    PapanActivity.MODE_PAPAN);
                            i.putExtra(PapanActivity.EXTRA_PAPAN, "stok-konten");
                            startActivity(i);
                        }
                    });
            seksi.addView(kartu, marginAtas(8));
        }

        View skill = kartuPapan("layers", Bahasa.t("daftarSkill"), 0,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Intent i = new Intent(MainActivity.this,
                                PapanActivity.class);
                        i.putExtra(PapanActivity.EXTRA_MODE,
                                PapanActivity.MODE_SKILL);
                        startActivity(i);
                    }
                });
        seksi.addView(skill, marginAtas(10));
        return seksi;
    }

    /** Kartu entri papan: kotak ikon + nama + lencana menunggu + ›. */
    private View kartuPapan(String ikon, String nama, int lencana,
                            View.OnClickListener aksi) {
        LinearLayout kartu = new LinearLayout(this);
        kartu.setOrientation(LinearLayout.HORIZONTAL);
        kartu.setGravity(Gravity.CENTER_VERTICAL);
        kartu.setPadding(dp(14), dp(12), dp(14), dp(12));
        kartu.setBackground(Tema.latarKartu(this));
        kartu.setClickable(true);
        kartu.setFocusable(true);
        kartu.setOnClickListener(aksi);

        LinearLayout kotak = new LinearLayout(this);
        kotak.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable latar =
                new android.graphics.drawable.GradientDrawable();
        latar.setColor(Tema.PANEL2);
        latar.setCornerRadius(dp(9));
        kotak.setBackground(latar);
        kotak.addView(new IkonPapan(this, ikon, Tema.TXT),
                new LinearLayout.LayoutParams(dp(19), dp(19)));
        kartu.addView(kotak, new LinearLayout.LayoutParams(dp(34), dp(34)));

        TextView namaV = new TextView(this);
        namaV.setText(nama);
        namaV.setTextColor(Tema.TXT);
        namaV.setTextSize(14.5f);
        namaV.setTypeface(namaV.getTypeface(), android.graphics.Typeface.BOLD);
        namaV.setSingleLine(true);
        namaV.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lpNama = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpNama.leftMargin = dp(11);
        kartu.addView(namaV, lpNama);

        if (lencana > 0) {
            TextView b = new TextView(this);
            b.setText(String.valueOf(lencana));
            b.setTextColor(android.graphics.Color.WHITE);
            b.setTextSize(11);
            b.setTypeface(b.getTypeface(), android.graphics.Typeface.BOLD);
            b.setGravity(Gravity.CENTER);
            android.graphics.drawable.GradientDrawable lb =
                    new android.graphics.drawable.GradientDrawable();
            lb.setColor(0xFFE5484D);
            lb.setCornerRadius(dp(10));
            b.setBackground(lb);
            b.setPadding(dp(5), 0, dp(5), 0);
            LinearLayout.LayoutParams lpB = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(19));
            lpB.leftMargin = dp(8);
            kartu.addView(b, lpB);
        }

        TextView panah = new TextView(this);
        panah.setText("›");
        panah.setTextColor(Tema.MUT);
        panah.setTextSize(20);
        LinearLayout.LayoutParams lpP = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lpP.leftMargin = dp(8);
        kartu.addView(panah, lpP);
        return kartu;
    }

    /** Baris merek ala .logo sidebar desktop: mark 28dp radius 8 + nama 15sp/700. */
    private View barisMerek() {
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        baris.setGravity(Gravity.CENTER_VERTICAL);

        ImageView mark = new ImageView(this);
        // PNG merek khusus: @mipmap/ic_launcher di API 26+ menunjuk XML ikon
        // adaptif sehingga tidak bisa di-decode jadi Bitmap.
        Bitmap ikon = BitmapFactory.decodeResource(getResources(), R.drawable.ic_brand);
        mark.setImageBitmap(ikon);
        mark.setScaleType(ImageView.ScaleType.CENTER_CROP);
        // Sudut membulat 8dp seperti .logo .mark desktop.
        mark.setClipToOutline(true);
        mark.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(8));
            }
        });
        baris.addView(mark, new LinearLayout.LayoutParams(dp(28), dp(28)));

        TextView nama = new TextView(this);
        nama.setText("Muse Hub");
        nama.setTextColor(Tema.TXT);
        nama.setTextSize(15);
        nama.setTypeface(nama.getTypeface(), android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams lpNama = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpNama.leftMargin = dp(9);
        baris.addView(nama, lpNama);

        // Pintu Pengaturan (v1.5.0) — padanan nav Pengaturan sidebar desktop.
        baris.addView(new View(this), new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView pengaturan = Tema.tombolKecil(this, Bahasa.t("pengaturan"));
        pengaturan.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this,
                        PengaturanActivity.class));
            }
        });
        baris.addView(pengaturan);
        return baris;
    }

    /** Panel keadaan kosong ala .hubempty desktop: radius 14, padding 22x18. */
    private View panelKosong() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Tema.latarPanel(this, 14));
        panel.setPadding(dp(18), dp(22), dp(18), dp(22));

        TextView t = new TextView(this);
        t.setText(Bahasa.t("kosongJudul"));
        t.setTextColor(Tema.TXT);
        t.setTextSize(16);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        panel.addView(t);

        TextView p = new TextView(this);
        p.setText(Bahasa.t("kosongIsi"));
        p.setTextColor(Tema.SUB);
        p.setTextSize(13.5f);
        p.setLineSpacing(0, 1.6f);
        panel.addView(p, marginAtas(6));
        return panel;
    }

    /** Panel disclaimer Beranda desktop (.panel: radius 16, padding 18). */
    private View panelDisclaimer() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Tema.latarPanel(this, 16));
        panel.setPadding(dp(18), dp(18), dp(18), dp(18));

        TextView t = new TextView(this);
        t.setText(Bahasa.t("disclaimerJudul"));
        t.setTextColor(Tema.TXT);
        t.setTextSize(16);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        panel.addView(t);

        TextView p = new TextView(this);
        p.setText(Bahasa.t("disclaimerIsi"));
        p.setTextColor(Tema.SUB);
        p.setTextSize(13.5f);
        p.setLineSpacing(0, 1.6f);
        panel.addView(p, marginAtas(6));

        LinearLayout.LayoutParams lp = marginAtas(16);
        panel.setLayoutParams(lp);
        return panel;
    }

    /**
     * Kartu akun ala .rowitem desktop: panel putih radius 14, padding
     * 12/14/11, avatar ubin piksel 38dp, nama 14sp/600, baris status
     * titik + teks 11.5sp. Di bawahnya blok kuota (v1.3.0) selebar kartu.
     * Status + kuota dibaca dari laporan proses akun (StatusAkun) —
     * Beranda tidak menebak sesi dari luar.
     */
    private View buatKartu(final Roster.Entri e) {
        StatusAkun.Laporan lap = StatusAkun.baca(this, e.slot);
        StatusAkun.Vonis vonis = StatusAkun.vonis(lap, e.pernahDibuka,
                System.currentTimeMillis());

        LinearLayout kartu = new LinearLayout(this);
        kartu.setOrientation(LinearLayout.VERTICAL);
        kartu.setPadding(dp(14), dp(12), dp(14), dp(11));
        kartu.setBackground(Tema.latarKartu(this));
        kartu.setClickable(true);
        kartu.setFocusable(true);

        LinearLayout atas = new LinearLayout(this);
        atas.setOrientation(LinearLayout.HORIZONTAL);
        atas.setGravity(Gravity.CENTER_VERTICAL);
        kartu.addView(atas);

        PixelAvatarView avatar = new PixelAvatarView(this);
        avatar.setAkun(e.nama, e.warna, Slot.warnaTerangUntukWarna(e.warna));
        atas.addView(avatar, new LinearLayout.LayoutParams(dp(38), dp(38)));

        LinearLayout tengah = new LinearLayout(this);
        tengah.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lpTengah = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpTengah.leftMargin = dp(11);
        atas.addView(tengah, lpTengah);

        TextView nama = new TextView(this);
        nama.setText(e.nama);
        nama.setTextColor(Tema.TXT);
        nama.setTextSize(14);
        nama.setTypeface(nama.getTypeface(), android.graphics.Typeface.BOLD);
        nama.setSingleLine(true);
        nama.setEllipsize(TextUtils.TruncateAt.END);
        tengah.addView(nama);

        LinearLayout barisStatus = new LinearLayout(this);
        barisStatus.setOrientation(LinearLayout.HORIZONTAL);
        barisStatus.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lpStatus = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpStatus.topMargin = dp(2);
        tengah.addView(barisStatus, lpStatus);

        View titik = Tema.titikStatus(this, vonis.warna);
        barisStatus.addView(titik, new LinearLayout.LayoutParams(dp(7), dp(7)));

        TextView status = new TextView(this);
        status.setText(vonis.teks);
        int warnaStatus = Tema.MUT;
        if ("warn".equals(vonis.kunci)) warnaStatus = Tema.WARN_T;
        else if ("bad".equals(vonis.kunci)) warnaStatus = Tema.DANGER;
        status.setTextColor(warnaStatus);
        status.setTextSize(11.5f);
        LinearLayout.LayoutParams lpTeks = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpTeks.leftMargin = dp(5);
        barisStatus.addView(status, lpTeks);

        kartu.addView(blokKuota(e, lap), marginAtas(9));

        kartu.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaAkun(e);
            }
        });
        kartu.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                dialogKelola(e);
                return true;
            }
        });
        return kartu;
    }

    /**
     * Blok kuota token di kartu — struktur repo D (header "Kuota Token"
     * + nama paket + cap Sync; baris Weekly; baris Additional), token
     * visual desktop. Tanpa model: teks redup "Kuota token: belum
     * dimuat" TANPA bar (bar 0% akan mengaku pemakaian terukur yang
     * tidak pernah dimuat — aturan desktop lib/sidebar-token).
     */
    private View blokKuota(Roster.Entri e, StatusAkun.Laporan lap) {
        LinearLayout blok = new LinearLayout(this);
        blok.setOrientation(LinearLayout.VERTICAL);

        Kuota.Model m = lap.kuota;
        if (m == null) {
            TextView t = new TextView(this);
            t.setText(Bahasa.t("kuotaBelum"));
            t.setTextColor(Tema.MUT);
            t.setTextSize(11.5f);
            blok.addView(t);
            return blok;
        }

        // Kepala blok: judul + nama paket | cap waktu sinkron.
        LinearLayout kepala = new LinearLayout(this);
        kepala.setOrientation(LinearLayout.HORIZONTAL);
        kepala.setGravity(Gravity.CENTER_VERTICAL);
        blok.addView(kepala);

        TextView judul = new TextView(this);
        judul.setText(Bahasa.t("kuotaJudul"));
        judul.setTextColor(Tema.TXT);
        judul.setTextSize(12);
        judul.setTypeface(judul.getTypeface(), android.graphics.Typeface.BOLD);
        kepala.addView(judul);

        if (!m.planName.isEmpty()) {
            TextView paket = new TextView(this);
            paket.setText(m.planName);
            paket.setTextColor(Tema.SUB);
            paket.setTextSize(11);
            paket.setSingleLine(true);
            paket.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams lpPaket = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lpPaket.leftMargin = dp(7);
            kepala.addView(paket, lpPaket);
        } else {
            kepala.addView(new View(this), new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        TextView sync = new TextView(this);
        sync.setText("Sync " + StatusAkun.jamSingkat(m.fetchedAt));
        sync.setTextColor(Tema.MUT);
        sync.setTextSize(10.5f);
        kepala.addView(sync);

        if (m.weeklyUsedPercent != null) {
            String kanan = m.weeklyUsedPercent + "% used";
            if (!m.weeklyResetText.isEmpty()) {
                kanan += " • Reset " + m.weeklyResetText;
            }
            blok.addView(barisBarKuota("Weekly", kanan,
                    m.weeklyUsedPercent, m.peringatan(), Tema.ACCENT),
                    marginAtas(7));
        }

        if (m.additionalUsedPercent != null || !m.additionalLeftText.isEmpty()) {
            String label = m.additionalPermanent
                    ? "Additional • Permanen" : "Additional";
            String kanan = "";
            if (m.additionalUsedPercent != null) {
                kanan = m.additionalUsedPercent + "% used";
            }
            if (!m.additionalLeftText.isEmpty()) {
                kanan = kanan.isEmpty()
                        ? m.additionalLeftText
                        : kanan + " • " + m.additionalLeftText;
            }
            blok.addView(barisBarKuota(label, kanan,
                    m.additionalUsedPercent, false, e.warna),
                    marginAtas(7));
        }

        if (m.stale) {
            TextView basi = new TextView(this);
            basi.setText(Bahasa.t("kuotaBasi").replace("{when}",
                    StatusAkun.jamSingkat(m.fetchedAt)));
            basi.setTextColor(Tema.WARN_T);
            basi.setTextSize(11);
            blok.addView(basi, marginAtas(5));
        }
        return blok;
    }

    /** Satu baris bar kuota: label kiri, nilai kanan, bar 4dp di bawah. */
    private View barisBarKuota(String label, String nilai, Integer persen,
                               boolean peringatan, int warnaIsi) {
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.VERTICAL);

        LinearLayout teks = new LinearLayout(this);
        teks.setOrientation(LinearLayout.HORIZONTAL);
        teks.setGravity(Gravity.CENTER_VERTICAL);
        baris.addView(teks);

        TextView kiri = new TextView(this);
        kiri.setText(label);
        kiri.setTextColor(Tema.TXT);
        kiri.setTextSize(11);
        teks.addView(kiri, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView kanan = new TextView(this);
        kanan.setText(nilai);
        kanan.setTextColor(peringatan ? Tema.WARN_T : Tema.SUB);
        kanan.setTextSize(11);
        if (peringatan) {
            kanan.setTypeface(kanan.getTypeface(), android.graphics.Typeface.BOLD);
        }
        kanan.setSingleLine(true);
        kanan.setEllipsize(TextUtils.TruncateAt.END);
        teks.addView(kanan);

        if (persen != null) {
            View bar = Tema.barToken(this, persen,
                    peringatan ? Tema.WARN : warnaIsi);
            LinearLayout.LayoutParams lpBar = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(4));
            lpBar.topMargin = dp(4);
            baris.addView(bar, lpBar);
        }
        return baris;
    }

    private LinearLayout.LayoutParams marginAtas(int dpVal) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(dpVal);
        return lp;
    }

    private void bukaAkun(Roster.Entri e) {
        Class<? extends AccountActivity> kelas = Slot.kelasUntuk(e.slot);
        if (kelas == null) return;
        e.pernahDibuka = true;
        roster.simpan(this);
        Intent intent = new Intent(this, kelas);
        intent.putExtra(AccountActivity.EXTRA_NAMA, e.nama);
        intent.putExtra(AccountActivity.EXTRA_SLOT, e.slot);
        startActivity(intent);
    }

    // ---- Tambah akun ----

    private void dialogTambah() {
        if (roster.slotBebasTerendah() < 0) {
            new AlertDialog.Builder(this)
                    .setTitle(Bahasa.t("slotPenuhJudul"))
                    .setMessage(Bahasa.t("slotPenuhPesan")
                            .replace("{maks}", String.valueOf(Slot.MAKS)))
                    .setPositiveButton(Bahasa.t("mengerti"), null)
                    .show();
            return;
        }
        final EditText input = new EditText(this);
        input.setHint(Bahasa.t("namaPetunjuk"));
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle(Bahasa.t("tambahJudul"))
                .setMessage(Bahasa.t("tambahPesan"))
                .setView(input)
                .setPositiveButton(Bahasa.t("simpan"), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String nama = input.getText().toString().trim();
                        if (nama.isEmpty()) {
                            Toast.makeText(MainActivity.this,
                                    Bahasa.t("namaKosong"), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        Roster.Entri e = roster.tambah(nama);
                        if (e == null) {
                            Toast.makeText(MainActivity.this,
                                    Bahasa.t("slotPenuhToast"), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        roster.simpan(MainActivity.this);
                        bangunUlang();
                    }
                })
                .setNegativeButton(Bahasa.t("batal"), null)
                .show();
    }

    // ---- Kelola akun (tekan lama) ----

    private void dialogKelola(final Roster.Entri e) {
        CharSequence[] pilihan = {Bahasa.t("gantiNama"),
                Bahasa.t("gantiWarna"), Bahasa.t("hapusAkun")};
        new AlertDialog.Builder(this)
                .setTitle(e.nama)
                .setItems(pilihan, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) {
                            dialogGantiNama(e);
                        } else if (which == 1) {
                            dialogGantiWarna(e);
                        } else if (which == 2) {
                            dialogHapus(e);
                        }
                    }
                })
                .show();
    }

    /**
     * Pemilih warna aksen (v1.5.0) — padanan APK dari pengeditan label
     * divisi + warna aksen di Pengaturan desktop: 8 warna palet desktop
     * (account-meta PALETTE), disimpan di roster dan dipakai avatar,
     * bar Additional, strip Ruang, dan gelembung. Pilihan aktif ditandai.
     */
    private void dialogGantiWarna(final Roster.Entri e) {
        final int n = Slot.jumlahWarna();
        CharSequence[] item = new CharSequence[n];
        final int aktif = Slot.indeksWarna(e.warna);
        for (int i = 0; i < n; i++) {
            item[i] = (i == aktif ? "✓ " : "")
                    + Bahasa.t(Slot.kunciNamaWarna(Slot.warnaPalet(i)));
        }
        new AlertDialog.Builder(this)
                .setTitle(Bahasa.t("gantiWarna") + " — " + e.nama)
                .setItems(item, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        e.warna = Slot.warnaPalet(which);
                        roster.simpan(MainActivity.this);
                        bangunUlang();
                    }
                })
                .setNegativeButton(Bahasa.t("batal"), null)
                .show();
    }

    private void dialogGantiNama(final Roster.Entri e) {
        final EditText input = new EditText(this);
        input.setText(e.nama);
        input.setSingleLine(true);
        input.setSelection(input.getText().length());
        new AlertDialog.Builder(this)
                .setTitle(Bahasa.t("gantiNama"))
                .setView(input)
                .setPositiveButton(Bahasa.t("simpan"), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String nama = input.getText().toString().trim();
                        if (nama.isEmpty()) {
                            Toast.makeText(MainActivity.this,
                                    Bahasa.t("namaKosong"), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        e.nama = nama;
                        roster.simpan(MainActivity.this);
                        bangunUlang();
                    }
                })
                .setNegativeButton(Bahasa.t("batal"), null)
                .show();
    }

    private void dialogHapus(final Roster.Entri e) {
        new AlertDialog.Builder(this)
                .setTitle(Bahasa.t("hapusAkun"))
                .setMessage(Bahasa.t("hapusPesan").replace("{nama}", e.nama))
                .setPositiveButton(Bahasa.t("hapus"), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        int slot = e.slot;
                        roster.hapus(slot);
                        roster.simpan(MainActivity.this);
                        StatusAkun.hapus(MainActivity.this, slot);
                        RuangObrolan.hapusDataSlot(MainActivity.this, slot);
                        hapusDataWebViewSlot(slot);
                        bangunUlang();
                        Toast.makeText(MainActivity.this,
                                Bahasa.t("akunDihapus"), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(Bahasa.t("batal"), null)
                .show();
    }

    /**
     * Upaya hapus folder data WebView milik slot (cookie + penyimpanan sesi).
     * Sifatnya best-effort: bila proses slot sedang hidup, sebagian berkas
     * bisa tertahan/tercipta lagi oleh proses itu — sesi di dalam proses yang
     * masih berjalan baru benar-benar hilang saat prosesnya mati. Lihat
     * HASIL-APK.md untuk catatan jujurnya.
     */
    private void hapusDataWebViewSlot(int slot) {
        try {
            File dir = new File(getDataDir(), HubApplication.namaFolderDataSlot(slot));
            hapusRekursif(dir);
        } catch (Throwable ignored) {
        }
    }

    private static void hapusRekursif(File f) {
        if (f == null || !f.exists()) return;
        File[] anak = f.listFiles();
        if (anak != null) {
            for (File a : anak) hapusRekursif(a);
        }
        // Hasil delete sengaja tidak diperiksa — best-effort.
        f.delete();
    }

    private int dp(int v) {
        return Tema.dp(this, v);
    }
}
