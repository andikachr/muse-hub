package id.gegevision.musehub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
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
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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

    /** True selagi menunggu jawaban dialog izin notifikasi untuk
     *  Bangunkan Semua (Task 6): hasil dialog dibaca di
     *  onRequestPermissionsResult, baru lalu bangunkan dijalankan —
     *  izin ditolak = keterangan di UI, bukan crash, dan cooldown
     *  tidak dikonsumsi (tidak ada notifikasi yang terkirim). */
    private boolean bangunkanMenungguIzin = false;

    /** Request code pemilih galeri avatar custom (Task 18, SAF). */
    private static final int MINTA_AVATAR = 51;
    /** Slot yang sedang memilih foto avatar (jawaban di onActivityResult). */
    private int avatarSlotMenunggu = 0;
    /** Cache memori bitmap avatar scrape per slot + URL asalnya. */
    private static final Map<Integer, Bitmap> cacheAvatar = new HashMap<>();
    private static final Map<Integer, String> cacheAvatarUrl = new HashMap<>();
    /** Slot yang unduhan avatar scrape-nya sedang berjalan. */
    private static final Set<Integer> unduhAvatarJalan = new HashSet<>();

    private final Runnable segarBerkala = new Runnable() {
        @Override
        public void run() {
            if (!tandaSemuaStatus().equals(tandaStatus)) {
                bangunUlang();
            }
            handlerBeranda.postDelayed(this, 30_000L);
        }
    };

    /** Bangun ulang sekali sesudah COOL/prune dikirim (Task 8): entri
     *  hangat dihapus proses slot di `cool()` — tampilan disegarkan
     *  sesudah jeda singkat supaya baris warm yang berhasil didinginkan
     *  hilang; bila `cool()` ditolak (bel/kirim tertunda), barisnya
     *  tetap tampil karena entrinya tetap ada. Dibersihkan di onPause
     *  seperti `segarBerkala`. */
    private final Runnable segarSesudahCool = new Runnable() {
        @Override
        public void run() {
            bangunUlang();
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
        // Log unduhan (Task 14): segarkan status entri `mengunduh`
        // lewat DownloadManager.Query saat kembali ke Beranda.
        AccountRuntime.segarkanStatusUnduhan(this);
        // Warm-cap 3 (Task 8): prune saat kembali ke Beranda — korban
        // terlama didinginkan lewat intent COOL ke proses slotnya.
        // Bila ada korban, segarkan tampilan sekali sesudah jeda supaya
        // baris warm yang berhasil didinginkan hilang dari seksi Sesi.
        int dingin = pruneWarm();
        bangunUlang();
        handlerBeranda.removeCallbacks(segarBerkala);
        handlerBeranda.postDelayed(segarBerkala, 30_000L);
        handlerBeranda.removeCallbacks(segarSesudahCool);
        if (dingin > 0) {
            handlerBeranda.postDelayed(segarSesudahCool, 1500L);
        }
    }

    @Override
    protected void onPause() {
        handlerBeranda.removeCallbacks(segarBerkala);
        handlerBeranda.removeCallbacks(segarSesudahCool);
        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == Notifikasi.REQ_NOTIF && bangunkanMenungguIzin) {
            bangunkanMenungguIzin = false;
            if (Notifikasi.izinAda(this)) {
                jalankanBangunkan();
            } else {
                Toast.makeText(this, Bahasa.t("bangunkanIzinDitolak"),
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    /**
     * Bangunkan Semua (Task 6): cek cooldown dulu — tekan kedua dalam
     * 5 menit ditolak + tampil sisa menit:detik. Bila cooldown lolos
     * dan izin notifikasi belum ada, minta izin dulu lewat SATU helper
     * Task 4 (`Notifikasi.mintaIzin`); hasilnya dibaca di
     * onRequestPermissionsResult. Izin sudah ada → langsung jalan.
     */
    private void tekanBangunkan() {
        long sekarang = System.currentTimeMillis();
        if (!Preferensi.bolehBangunkan(Preferensi.wakeLastAt, sekarang)) {
            long sisa = Preferensi.sisaBangunkanMs(
                    Preferensi.wakeLastAt, sekarang);
            Toast.makeText(this, Bahasa.t("bangunkanCooldown")
                    .replace("{sisa}", sisaMenitDetik(sisa)),
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (Notifikasi.izinAda(this)) {
            jalankanBangunkan();
        } else {
            bangunkanMenungguIzin = true;
            Notifikasi.mintaIzin(this);
        }
    }

    /**
     * Kirim notifikasi bangunkan ke semua slot login-`ya`. `wakeLastAt`
     * hanya ditulis bila minimal satu notifikasi terkirim — paritas
     * desktop Task 5: tekan yang hasilnya 0 terkirim (tidak ada akun
     * login) TIDAK mengonsumsi cooldown, jadi tekan berikutnya tidak
     * ditahan sia-sia.
     */
    private void jalankanBangunkan() {
        long sekarang = System.currentTimeMillis();
        Notifikasi.HasilBangunkan hasil =
                Notifikasi.bangunkanSemua(this, roster.daftar);
        if (hasil.terkirim > 0) {
            Preferensi.wakeLastAt = sekarang;
            Preferensi.simpan(this);
            Toast.makeText(this, Bahasa.t("bangunkanSelesai")
                    .replace("{n}", String.valueOf(hasil.terkirim)),
                    Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this, Bahasa.t("bangunkanTidakAda"),
                    Toast.LENGTH_LONG).show();
        }
    }

    /** Sisa cooldown sebagai menit:detik ("4:59"), detik dibulatkan ke atas. */
    private static String sisaMenitDetik(long sisaMs) {
        long detik = (sisaMs + 999L) / 1000L;
        long menit = detik / 60;
        long sisaDetik = detik % 60;
        return menit + ":" + (sisaDetik < 10 ? "0" + sisaDetik : "" + sisaDetik);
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
        // Riwayat aktivitas ikut ditandatangani: sesi dibuka dari
        // jendela akun harus menyegarkan kartu Aktivitas saat kembali
        // ke Beranda (bangunUlang di onResume sudah jalan, tapi
        // segarBerkala juga harus tahu bila berkas berubah).
        java.io.File berkasAktivitas = Aktivitas.berkas(getFilesDir());
        sb.append("aktivitas:").append(berkasAktivitas.isFile()
                ? berkasAktivitas.lastModified() + ":"
                        + berkasAktivitas.length() : "-").append(';');
        // (dibuka / didinginkan) harus membangun ulang seksi Sesi.
        // Tanda tangan memakai warmedAt — durasi dihitung saat render.
        sb.append("hangat:");
        for (Hangat.Entri e : Hangat.baca(getFilesDir())) {
            sb.append(e.slot).append(':').append(e.warmedAt).append(';');
        }
        return sb.toString();
    }

    private void bangunUlang() {
        // Tema/bahasa bisa berubah dari Pengaturan selama Beranda hidup.
        Tema.muat(this);
        Tema.aturBar(this, Tema.BG);
        roster = Roster.muat(this);

        ScrollView scroll = new ScrollView(this);
        // Wallpaper Beranda (Task 18): gradasi di belakang kartu —
        // kartu tetap --panel solid supaya teks terbaca. Task 18 r1
        // (I1): gradasi hanya saat tema teresolusi terang — di tema
        // gelap wallpaper dimatikan (Tema.wallpaperAktif) dan Beranda
        // kembali ke --bg, supaya teks di luar kartu tetap terbaca.
        if (Tema.wallpaperAktif(Preferensi.wallpaper, Preferensi.gelap)) {
            scroll.setBackgroundResource(
                    Tema.wallpaperRes(Preferensi.wallpaper));
        } else {
            scroll.setBackgroundColor(Tema.BG);
        }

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

        // Pintu Broadcast (Task 4 ATM Musenatix): kirim satu pesan sebagai
        // chat baru ke beberapa akun. Bukan pengganti relay ruang.
        TextView broadcast = Tema.tombol(this, Bahasa.t("broadcast"), false);
        broadcast.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, BroadcastActivity.class));
            }
        });
        LinearLayout.LayoutParams lpBroadcast = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpBroadcast.topMargin = dp(10);
        kolom.addView(broadcast, lpBroadcast);

        // Pintu Bangunkan Semua (Task 6 ATM Musenatix): satu notifikasi
        // sistem per akun login-`ya` (kanal "Akun Muse"); ketuk
        // notifikasi membuka slot itu. Bukan pengganti relay ruang.
        TextView bangunkan = Tema.tombol(this, Bahasa.t("bangunkanSemua"), false);
        bangunkan.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tekanBangunkan();
            }
        });
        LinearLayout.LayoutParams lpBangunkan = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpBangunkan.topMargin = dp(10);
        kolom.addView(bangunkan, lpBangunkan);

        // Pintu Log Unduhan (Task 14 ATM Musenatix): layar log
        // `unduhan/log.jsonl` yang ditulis proses akun lewat
        // DownloadListener. Teks literal Indonesia: Bahasa.java di luar
        // daftar file Step 5 brief tugas ini (paritas EN tindak lanjut).
        TextView logUnduhan = Tema.tombol(this, "Log Unduhan", false);
        logUnduhan.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this,
                        LogUnduhanActivity.class));
            }
        });
        LinearLayout.LayoutParams lpLogUnduhan = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpLogUnduhan.topMargin = dp(10);
        kolom.addView(logUnduhan, lpLogUnduhan);

        // Seksi PAPAN KERJA (v1.6.0) — padanan seksi papan di sidebar
        // desktop: satu kartu per papan dari data hub-data.json (nama +
        // ikon dari data, lencana merah = item menunggu yang belum
        // diputus), lalu kartu Daftar Skill. Tanpa berkas data, desktop
        // menampilkan papan Stok Konten bawaan — di sini pun begitu,
        // dan halamannya menjelaskan cara mengimpor datanya.
        kolom.addView(seksiPapan(), marginAtas(18));

        // Kartu AKTIVITAS 7 HARI (Task 16): grafik sesi dibuka per
        // hari — BUKAN balasan (balasan dihitung Task 12, desktop
        // Task 15 menghitung balasan; jangan samakan).
        kolom.addView(kartuAktivitas(), marginAtas(16));

        if (roster.daftar.isEmpty()) {
            kolom.addView(panelKosong(), marginAtas(16));
        } else {
            TextView seksi = new TextView(this);
            seksi.setText(Bahasa.t("pilihAkun"));
            seksi.setTextColor(Tema.TXT);
            seksi.setTextSize(16);
            seksi.setTypeface(seksi.getTypeface(), android.graphics.Typeface.BOLD);
            kolom.addView(seksi, marginAtas(16));

            // Kartu akun (Task 18): Daftar (menumpuk, perilaku lama)
            // atau Grid 2 kolom — wadahnya dibangun daftarKartu().
            kolom.addView(daftarKartu(), marginAtas(12));

            TextView kaki = new TextView(this);
            kaki.setText(Bahasa.t("kapasitas")
                    .replace("{maks}", String.valueOf(Slot.MAKS)));
            kaki.setTextColor(Tema.MUT);
            kaki.setTextSize(12);
            kolom.addView(kaki, marginAtas(12));
        }

        // Seksi SESI & MEMORI (Task 8): daftar WebView yang sedang
        // hangat di RAM + tombol tutup per slot; 0 warm -> teks jujur.
        kolom.addView(seksiSesi(), marginAtas(16));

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

    /**
     * Kartu AKTIVITAS 7 HARI (Task 16): 7 batang vertikal sesi dibuka
     * per hari, tinggi proporsional terhadap hari tersibuk. Batang 0
     * tetap tampil sebagai garis dasar 2dp — bukan hilang (hari kosong
     * = 0, bukan tidak ada). Teks literal Indonesia: Bahasa.java di
     * luar daftar file Step 5 brief (paritas EN tindak lanjut, pola
     * tombol "Log Unduhan" Task 14). Token warna dari Tema.
     */
    private View kartuAktivitas() {
        LinearLayout kartu = new LinearLayout(this);
        kartu.setOrientation(LinearLayout.VERTICAL);
        kartu.setPadding(dp(14), dp(12), dp(14), dp(12));
        kartu.setBackground(Tema.latarKartu(this));

        TextView judul = new TextView(this);
        judul.setText("Aktivitas 7 hari");
        judul.setTextColor(Tema.TXT);
        judul.setTextSize(16);
        judul.setTypeface(judul.getTypeface(), android.graphics.Typeface.BOLD);
        kartu.addView(judul);

        TextView petunjuk = new TextView(this);
        petunjuk.setText("Sesi dibuka per hari, tujuh hari terakhir.");
        petunjuk.setTextColor(Tema.SUB);
        petunjuk.setTextSize(13);
        petunjuk.setLineSpacing(0, 1.55f);
        kartu.addView(petunjuk, marginAtas(6));

        java.util.List<Aktivitas.Batang> batang = Aktivitas.tujuhBatang(
                Aktivitas.baca(getFilesDir()), Aktivitas.hariIni());
        int maks = 0;
        for (Aktivitas.Batang b : batang) {
            if (b.nilai > maks) maks = b.nilai;
        }

        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        kartu.addView(baris, marginAtas(12));

        for (Aktivitas.Batang b : batang) {
            LinearLayout kolom = new LinearLayout(this);
            kolom.setOrientation(LinearLayout.VERTICAL);
            baris.addView(kolom, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView angka = new TextView(this);
            angka.setText(String.valueOf(b.nilai));
            angka.setTextColor(Tema.TXT);
            angka.setTextSize(12);
            angka.setTypeface(angka.getTypeface(), android.graphics.Typeface.BOLD);
            angka.setGravity(Gravity.CENTER);
            kolom.addView(angka, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));

            // Wadah tinggi tetap 64dp; batang menempel ke bawah supaya
            // garis dasar semua kolom sejajar walau nilainya beda.
            android.widget.FrameLayout wadah =
                    new android.widget.FrameLayout(this);
            LinearLayout.LayoutParams lpWadah = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(64));
            lpWadah.topMargin = dp(6);
            kolom.addView(wadah, lpWadah);

            int tinggi = maks == 0 ? 2 : (b.nilai == 0 ? 2
                    : Math.max(6, Math.round(64f * b.nilai / maks)));
            View bar = new View(this);
            android.graphics.drawable.GradientDrawable latar =
                    new android.graphics.drawable.GradientDrawable();
            latar.setColor(Tema.ACCENT);
            latar.setCornerRadius(dp(2));
            bar.setBackground(latar);
            android.widget.FrameLayout.LayoutParams lpBar =
                    new android.widget.FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, dp(tinggi),
                            Gravity.BOTTOM);
            lpBar.leftMargin = dp(3);
            lpBar.rightMargin = dp(3);
            wadah.addView(bar, lpBar);

            TextView label = new TextView(this);
            label.setText(b.label);
            label.setTextColor(Tema.MUT);
            label.setTextSize(11);
            label.setGravity(Gravity.CENTER);
            kolom.addView(label, marginAtas(4));
        }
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
     * Wadah kartu akun (Task 18): LinearLayout vertikal (Daftar,
     * perilaku lama) atau GridLayout 2 kolom (Grid). Kartu yang
     * sama dipakai di dua wadah — hanya LayoutParams-nya yang
     * berbeda (lebar 0 + bobot kolom di Grid).
     */
    private View daftarKartu() {
        if (Preferensi.TAMPILAN_GRID.equals(Preferensi.tampilan)) {
            android.widget.GridLayout grid = new android.widget.GridLayout(this);
            grid.setColumnCount(2);
            grid.setUseDefaultMargins(false);
            for (final Roster.Entri e : roster.daftar) {
                android.widget.GridLayout.LayoutParams lp =
                        new android.widget.GridLayout.LayoutParams();
                lp.width = 0;
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                lp.columnSpec = android.widget.GridLayout.spec(
                        android.widget.GridLayout.UNDEFINED, 1f);
                lp.rowSpec = android.widget.GridLayout.spec(
                        android.widget.GridLayout.UNDEFINED);
                lp.setMargins(dp(6), dp(6), dp(6), dp(6));
                grid.addView(buatKartu(e), lp);
            }
            return grid;
        }
        LinearLayout daftar = new LinearLayout(this);
        daftar.setOrientation(LinearLayout.VERTICAL);
        boolean pertama = true;
        for (final Roster.Entri e : roster.daftar) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = pertama ? 0 : dp(12);
            daftar.addView(buatKartu(e), lp);
            pertama = false;
        }
        return daftar;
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

        atas.addView(avatarUntuk(e),
                new LinearLayout.LayoutParams(dp(38), dp(38)));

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

        // Tombol Diagnostik (Task 10): ada di tiap kartu slot, di bawah
        // blok kuota — membuka layar tangkapan probe slot ini.
        LinearLayout barisDiag = new LinearLayout(this);
        barisDiag.setOrientation(LinearLayout.HORIZONTAL);
        TextView diag = Tema.tombolKecil(this, Bahasa.t("diagLihat"));
        diag.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaDiagnostik(e);
            }
        });
        barisDiag.addView(diag);
        kartu.addView(barisDiag, marginAtas(9));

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

    // ---- Avatar kartu (Task 18) ----

    /** Ekstensi berkas avatar custom, urutan prioritas lookup. */
    private static final String[] EKSTENSI_AVATAR = {"jpg", "png", "webp"};

    /**
     * Nama berkas avatar custom slot N dari tipe MIME pemilih galeri
     * (Task 18). Hanya jpg/png/webp yang dipertahankan; yang lain
     * (gif, dll.) disimpan sebagai jpg. Logika murni, bisa diuji JVM
     * (`PolishTest`).
     */
    public static String namaBerkasAvatar(int slot, String mime) {
        String ext = "jpg";
        if ("image/png".equalsIgnoreCase(mime)) ext = "png";
        else if ("image/webp".equalsIgnoreCase(mime)) ext = "webp";
        return "avatar-slot" + slot + "." + ext;
    }

    /**
     * Berkas avatar custom slot ini bila ada (jpg menang atas
     * png/webp). Logika murni berkas, bisa diuji JVM (`PolishTest`).
     */
    public static File berkasAvatarKustom(File filesDir, int slot) {
        if (filesDir == null) return null;
        for (String ext : EKSTENSI_AVATAR) {
            File f = new File(filesDir, "avatar-slot" + slot + "." + ext);
            if (f.isFile()) return f;
        }
        return null;
    }

    /** Berkas cache bitmap avatar scrape slot ini (jpg). */
    private static File berkasCacheAvatar(File filesDir, int slot) {
        return new File(filesDir, "avatar-cache-slot" + slot + ".jpg");
    }

    /**
     * Avatar kartu (Task 18) — prioritas tampil (paritas desktop):
     * foto custom (berkas `avatar-slot<N>.*`) > URL scrape
     * (cache berkas / unduh latar) > pixel-avatar bawaan.
     * Foto bundar, dipotong tengah.
     */
    private View avatarUntuk(final Roster.Entri e) {
        File kustom = berkasAvatarKustom(getFilesDir(), e.slot);
        if (kustom != null) {
            Bitmap b = decodeAvatar(kustom);
            if (b != null) return gambarAvatar(potongLingkaran(b));
        }
        String url = e.avatarUrl == null ? "" : e.avatarUrl;
        if (!url.isEmpty()) {
            Bitmap cache = cacheAvatar.get(e.slot);
            if (cache != null && url.equals(cacheAvatarUrl.get(e.slot))) {
                return gambarAvatar(cache);
            }
            Bitmap dariCache = decodeAvatar(
                    berkasCacheAvatar(getFilesDir(), e.slot));
            if (dariCache != null) {
                Bitmap bundar = potongLingkaran(dariCache);
                cacheAvatar.put(e.slot, bundar);
                cacheAvatarUrl.put(e.slot, url);
                return gambarAvatar(bundar);
            }
            unduhAvatarLatar(e);
        }
        PixelAvatarView avatar = new PixelAvatarView(this);
        avatar.setAkun(e.nama, e.warna, Slot.warnaTerangUntukWarna(e.warna));
        return avatar;
    }

    /** ImageView berisi bitmap bundar (CENTER_CROP, 38dp di kartu). */
    private ImageView gambarAvatar(Bitmap bundar) {
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(bundar);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        return iv;
    }

    /** Decode berkas gambar dengan sampling supaya sisi terpanjang
     *  <= 256px (foto galeri bisa besar; avatar kartu hanya 38dp). */
    private static Bitmap decodeAvatar(File f) {
        if (f == null || !f.isFile()) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            int sisi = Math.max(o.outWidth, o.outHeight);
            o.inJustDecodeBounds = false;
            o.inSampleSize = 1;
            while (sisi / o.inSampleSize > 256) o.inSampleSize *= 2;
            return BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Potong bitmap jadi lingkaran (dipotong tengah ke persegi dulu). */
    private static Bitmap potongLingkaran(Bitmap src) {
        int sisi = Math.min(src.getWidth(), src.getHeight());
        Bitmap potong = Bitmap.createBitmap(src,
                (src.getWidth() - sisi) / 2,
                (src.getHeight() - sisi) / 2, sisi, sisi);
        Bitmap keluar = Bitmap.createBitmap(sisi, sisi,
                Bitmap.Config.ARGB_8888);
        Canvas kanvas = new Canvas(keluar);
        Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
        kanvas.drawCircle(sisi / 2f, sisi / 2f, sisi / 2f, cat);
        cat.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        kanvas.drawBitmap(potong, 0, 0, cat);
        return keluar;
    }

    /**
     * Unduh bitmap avatar scrape di thread latar + cache berkas
     * (Task 18, tanpa library luar). URL dicek ulang gerbang
     * hostname di sini; hanya image/* yang disimpan. Sesudah
     * tersimpan, Beranda dibangun ulang bila URL slot itu masih
     * sama (supaya avatar tampil tanpa membuka ulang aplikasi).
     * Satu unduhan per slot dalam penerbangan (guard
     * `unduhAvatarJalan`) — bangunUlang berkala tidak boleh
     * memicu unduhan ganda.
     */
    private void unduhAvatarLatar(final Roster.Entri e) {
        final String url = e.avatarUrl;
        final int slot = e.slot;
        if (url == null || url.isEmpty()) return;
        synchronized (unduhAvatarJalan) {
            if (!unduhAvatarJalan.add(slot)) return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    if (!AccountRuntime.isMuseAvatarUrl(url)) return;
                    HttpURLConnection c = (HttpURLConnection)
                            new URL(url).openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(8000);
                    c.setRequestProperty("User-Agent", "MuseHub-Android");
                    if (c.getResponseCode() != 200) return;
                    String ct = c.getContentType();
                    if (ct == null || !ct.startsWith("image/")) return;
                    Bitmap b = BitmapFactory.decodeStream(c.getInputStream());
                    if (b == null) return;
                    File f = berkasCacheAvatar(getFilesDir(), slot);
                    FileOutputStream out = new FileOutputStream(f);
                    b.compress(Bitmap.CompressFormat.JPEG, 85, out);
                    out.close();
                    cacheAvatar.put(slot, potongLingkaran(b));
                    cacheAvatarUrl.put(slot, url);
                    handlerBeranda.post(new Runnable() {
                        @Override
                        public void run() {
                            Roster r = Roster.muat(MainActivity.this);
                            Roster.Entri kini = r.cari(slot);
                            if (kini != null && url.equals(kini.avatarUrl)) {
                                bangunUlang();
                            }
                        }
                    });
                } catch (Throwable ignored) {
                } finally {
                    synchronized (unduhAvatarJalan) {
                        unduhAvatarJalan.remove(slot);
                    }
                }
            }
        }, "unduh-avatar").start();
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
        // Aktivitas 7 hari (Task 16): satu sesi dibuka = +1 hari ini.
        // Best-effort — kegagalan catat tidak boleh menghalangi akun dibuka.
        try {
            Aktivitas.catatBuka(getFilesDir());
        } catch (Throwable ignored) {
        }
        Intent intent = new Intent(this, kelas);
        intent.putExtra(AccountActivity.EXTRA_NAMA, e.nama);
        intent.putExtra(AccountActivity.EXTRA_SLOT, e.slot);
        startActivity(intent);
    }

    /** Buka layar Diagnostik probe kuota untuk slot ini (Task 10). */
    private void bukaDiagnostik(Roster.Entri e) {
        Intent intent = new Intent(this, DiagnosticsActivity.class);
        intent.putExtra(DiagnosticsActivity.EXTRA_SLOT, e.slot);
        intent.putExtra(AccountActivity.EXTRA_NAMA, e.nama);
        startActivity(intent);
    }

    // ---- Sesi & Memori / warm-cap 3 (Task 8 ATM Musenatix) ----

    /**
     * Seksi Sesi di Beranda: judul + teks jujur (verbatim brief) +
     * daftar warm ("Warm di RAM • <durasi>" + tombol Tutup per slot);
     * 0 warm -> teks "0 WebView terbuka". Durasi dihitung nyata dari
     * `warmedAt` di `hangat.json` — bukan angka karangan.
     */
    private View seksiSesi() {
        LinearLayout seksi = new LinearLayout(this);
        seksi.setOrientation(LinearLayout.VERTICAL);

        TextView judul = new TextView(this);
        judul.setText(Bahasa.t("sesiJudul"));
        judul.setTextColor(Tema.TXT);
        judul.setTextSize(16);
        judul.setTypeface(judul.getTypeface(), android.graphics.Typeface.BOLD);
        seksi.addView(judul);

        TextView jujur = new TextView(this);
        jujur.setText(Bahasa.t("sesiJujur"));
        jujur.setTextColor(Tema.SUB);
        jujur.setTextSize(13);
        jujur.setLineSpacing(0, 1.55f);
        seksi.addView(jujur, marginAtas(6));

        List<Hangat.Entri> hangat = Hangat.baca(getFilesDir());
        if (hangat.isEmpty()) {
            TextView nol = new TextView(this);
            nol.setText(Bahasa.t("sesiNol"));
            nol.setTextColor(Tema.MUT);
            nol.setTextSize(13);
            seksi.addView(nol, marginAtas(8));
            return seksi;
        }
        long sekarang = System.currentTimeMillis();
        boolean pertama = true;
        for (Hangat.Entri e : hangat) {
            seksi.addView(barisWarm(e, sekarang), marginAtas(pertama ? 10 : 8));
            pertama = false;
        }
        return seksi;
    }

    /** Satu baris warm: nama akun + "Warm di RAM • <durasi>" + tombol Tutup. */
    private View barisWarm(final Hangat.Entri e, long sekarang) {
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        baris.setGravity(Gravity.CENTER_VERTICAL);
        baris.setPadding(dp(14), dp(12), dp(14), dp(12));
        baris.setBackground(Tema.latarKartu(this));

        String nama = "Slot " + e.slot;
        if (roster != null) {
            Roster.Entri entri = roster.cari(e.slot);
            if (entri != null) nama = entri.nama;
        }

        LinearLayout teks = new LinearLayout(this);
        teks.setOrientation(LinearLayout.VERTICAL);
        baris.addView(teks, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView namaV = new TextView(this);
        namaV.setText(nama);
        namaV.setTextColor(Tema.TXT);
        namaV.setTextSize(14);
        namaV.setTypeface(namaV.getTypeface(), android.graphics.Typeface.BOLD);
        namaV.setSingleLine(true);
        namaV.setEllipsize(TextUtils.TruncateAt.END);
        teks.addView(namaV);

        TextView warm = new TextView(this);
        warm.setText(Bahasa.t("sesiWarm").replace("{durasi}",
                Hangat.formatDurasi(e.warmedAt, sekarang, Bahasa.inggris())));
        warm.setTextColor(Tema.MUT);
        warm.setTextSize(12);
        LinearLayout.LayoutParams lpWarm = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpWarm.topMargin = dp(2);
        teks.addView(warm, lpWarm);

        TextView tutup = Tema.tombolKecil(this, Bahasa.t("tutup"));
        tutup.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tutupWarm(e.slot);
            }
        });
        baris.addView(tutup);
        return baris;
    }

    /**
     * Prune warm ke cap 3 saat kembali ke Beranda. Langkah:
     * 1) entri basi (proses slot sudah mati — tidak ada WebView untuk
     *    didinginkan) dibersihkan saja dari registri, tanpa intent;
     * 2) korban = terlama kecuali yang punya bel ruang tertunda atau
     *    sedang dikirim Broadcast (`Hangat.pilihKorban`);
     * 3) tiap korban didinginkan lewat intent COOL ke proses slotnya.
     * Mengembalikan jumlah intent COOL yang dikirim. "Yang sedang
     * dibuka" tidak ada di sini: prune hanya berjalan saat Beranda di
     * depan, jadi tidak ada jendela akun yang sedang tampil; slot yang
     * sedang mengirim/relay dilindungi pengecualian + guard `cool()`.
     */
    private int pruneWarm() {
        File dir = getFilesDir();
        List<Hangat.Entri> daftar = Hangat.baca(dir);
        if (daftar.isEmpty()) return 0;
        long sekarang = System.currentTimeMillis();
        List<Hangat.Entri> hidup = new ArrayList<>();
        for (Hangat.Entri e : daftar) {
            if (prosesSlotHidup(e.slot, e.warmedAt, sekarang)) {
                hidup.add(e);
            } else {
                Hangat.hapus(dir, e.slot);
            }
        }
        if (hidup.isEmpty()) return 0;
        Set<Integer> kecuali = new HashSet<>();
        if (roster != null) {
            for (Roster.Entri e : roster.daftar) {
                if (!RuangObrolan.belTertunda(this, e.slot).isEmpty()) {
                    kecuali.add(e.slot);
                }
            }
        }
        for (BroadcastJob j : BroadcastJob.belumSelesai(dir)) {
            for (Integer s : j.targets) {
                if (BroadcastJob.STATUS_MENGIRIM.equals(j.statusSlot(s))) {
                    kecuali.add(s);
                }
            }
        }
        List<Integer> korban = Hangat.pilihKorban(hidup, Hangat.CAP, kecuali);
        for (int s : korban) kirimCool(s);
        return korban.size();
    }

    /**
     * Bukti proses slot hidup (pola StatusAkun): prosesnya berjalan
     * ATAU laporan status segar (heartbeat prober ≤ 3 menit) ATAU
     * entri hangat berumur < 60 detik (probe pertama prober baru
     * jalan 3 detik sesudah slot dibuka — slot yang baru dibuka tidak
     * boleh dikira mati). Proses yang mati tidak punya WebView di RAM,
     * jadi entrinya basi.
     *
     * Cek proses WAJIB ada (temuan live Task 8): Android membekukan
     * proses slot yang di-cache (`do_freezer_trap`) — proses beku
     * tetap memegang WebView hangatnya di RAM, hanya probernya yang
     * tidak jalan sehingga heartbeat-nya basi. Tanpa cek proses,
     * prune salah membersihkan entri slot yang WebView-nya masih
     * hangat (terbukti live: slot 2 hilang dari `hangat.json` padahal
     * proses `:akun_slot2` masih hidup dan beku).
     */
    private boolean prosesSlotHidup(int slot, long warmedAt, long sekarang) {
        if (prosesSlotBerjalan(slot)) return true;
        StatusAkun.Laporan l = StatusAkun.baca(this, slot);
        if (l.ada && sekarang - l.ts <= StatusAkun.SEGAR_MS) return true;
        return sekarang - warmedAt <= 60_000L;
    }

    /** True bila proses `:akun_slotN` ada di daftar proses aplikasi ini
     *  — termasuk yang sedang dibekukan sistem saat di-cache. Tanpa
     *  izin apa pun (proses sendiri). */
    private boolean prosesSlotBerjalan(int slot) {
        try {
            android.app.ActivityManager am =
                    (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
            if (am == null) return false;
            String nama = getPackageName() + ":akun_slot" + slot;
            java.util.List<android.app.ActivityManager.RunningAppProcessInfo> daftar =
                    am.getRunningAppProcesses();
            if (daftar == null) return false;
            for (android.app.ActivityManager.RunningAppProcessInfo p : daftar) {
                if (nama.equals(p.processName)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** Kirim intent COOL ke activity slot itu (singleTop): activity
     *  memanggil `AccountRuntime.cool()` lalu `finish()` sendiri.
     *  Tanpa animasi; entri hangat dihapus proses slot di `cool()`. */
    private void kirimCool(int slot) {
        Class<? extends AccountActivity> kelas = Slot.kelasUntuk(slot);
        if (kelas == null) return;
        Intent intent = new Intent(this, kelas);
        intent.setAction(AccountActivity.ACTION_COOL);
        intent.putExtra(AccountActivity.EXTRA_SLOT, slot);
        intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
        startActivity(intent);
    }

    /** Tutup manual satu warm dari seksi Sesi: kirim COOL, lalu segarkan
     *  tampilan sesudah jeda (lihat `segarSesudahCool`). Slotnya tetap
     *  ada di roster — yang hilang hanya WebView hangatnya. */
    private void tutupWarm(int slot) {
        kirimCool(slot);
        handlerBeranda.removeCallbacks(segarSesudahCool);
        handlerBeranda.postDelayed(segarSesudahCool, 1200L);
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
        // "Hapus foto avatar" hanya tampil bila ada yang bisa dihapus
        // (foto custom atau URL scrape) — pola kondisional yang sama
        // seperti tombol ekspor keputusan di Pengaturan.
        final boolean adaAvatar = berkasAvatarKustom(getFilesDir(), e.slot) != null
                || (e.avatarUrl != null && !e.avatarUrl.isEmpty());
        CharSequence[] pilihan = adaAvatar
                ? new CharSequence[]{Bahasa.t("gantiNama"),
                        Bahasa.t("gantiWarna"), teksPilihAvatar(),
                        teksHapusAvatar(), Bahasa.t("hapusAkun")}
                : new CharSequence[]{Bahasa.t("gantiNama"),
                        Bahasa.t("gantiWarna"), teksPilihAvatar(),
                        Bahasa.t("hapusAkun")};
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
                            pilihAvatar(e);
                        } else if (which == 3 && adaAvatar) {
                            hapusAvatar(e);
                        } else {
                            dialogHapus(e);
                        }
                    }
                })
                .show();
    }

    private String teksPilihAvatar() {
        return Bahasa.inggris() ? "Choose avatar photo" : "Pilih foto avatar";
    }

    private String teksHapusAvatar() {
        return Bahasa.inggris() ? "Remove avatar photo" : "Hapus foto avatar";
    }

    /**
     * Pilih foto avatar custom dari galeri (Task 18, SAF
     * ACTION_OPEN_DOCUMENT image/*). Jawabannya dibaca di
     * onActivityResult — berkas disalin ke filesDir, bukan path
     * aslinya (paritas desktop Task 17).
     */
    private void pilihAvatar(final Roster.Entri e) {
        avatarSlotMenunggu = e.slot;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        try {
            startActivityForResult(i, MINTA_AVATAR);
        } catch (Throwable t) {
            avatarSlotMenunggu = 0;
            Toast.makeText(this, Bahasa.inggris()
                            ? "No gallery app found" : "Tidak ada aplikasi galeri",
                    Toast.LENGTH_SHORT).show();
        }
    }

    /** Hapus foto avatar custom + URL scrape slot ini (kembali pixel). */
    private void hapusAvatar(final Roster.Entri e) {
        File kustom = berkasAvatarKustom(getFilesDir(), e.slot);
        if (kustom != null) kustom.delete();
        File cache = berkasCacheAvatar(getFilesDir(), e.slot);
        if (cache.isFile()) cache.delete();
        cacheAvatar.remove(e.slot);
        cacheAvatarUrl.remove(e.slot);
        if (e.avatarUrl != null && !e.avatarUrl.isEmpty()) {
            e.avatarUrl = "";
            roster.simpan(this);
        }
        bangunUlang();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != MINTA_AVATAR || resultCode != RESULT_OK
                || data == null || data.getData() == null) return;
        int slot = avatarSlotMenunggu;
        avatarSlotMenunggu = 0;
        if (slot <= 0) return;
        String mime = null;
        try {
            mime = getContentResolver().getType(data.getData());
        } catch (Throwable ignored) {
        }
        String nama = namaBerkasAvatar(slot, mime);
        try {
            InputStream in = getContentResolver().openInputStream(data.getData());
            if (in == null) return;
            File tujuan = new File(getFilesDir(), nama);
            FileOutputStream out = new FileOutputStream(tujuan);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.close();
            in.close();
            // Hapus varian ekstensi lain slot ini supaya lookup
            // berkasAvatarKustom tidak ambigu.
            for (String ext : EKSTENSI_AVATAR) {
                File lain = new File(getFilesDir(),
                        "avatar-slot" + slot + "." + ext);
                if (!lain.getName().equals(nama) && lain.isFile()) {
                    lain.delete();
                }
            }
            // Cache memori scrape tidak berlaku lagi (foto custom menang).
            cacheAvatar.remove(slot);
            cacheAvatarUrl.remove(slot);
            bangunUlang();
            Toast.makeText(this, Bahasa.inggris()
                            ? "Avatar photo saved" : "Foto avatar tersimpan",
                    Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(this, Bahasa.inggris()
                            ? "Could not copy photo" : "Foto tidak bisa disalin",
                    Toast.LENGTH_SHORT).show();
        }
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
                        Hangat.hapus(getFilesDir(), slot);
                        // Avatar (Task 18): foto custom + cache scrape
                        // + cache memori slot ini ikut terhapus.
                        File avatarKustom = berkasAvatarKustom(getFilesDir(), slot);
                        if (avatarKustom != null) avatarKustom.delete();
                        File avatarCache = berkasCacheAvatar(getFilesDir(), slot);
                        if (avatarCache.isFile()) avatarCache.delete();
                        cacheAvatar.remove(slot);
                        cacheAvatarUrl.remove(slot);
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
