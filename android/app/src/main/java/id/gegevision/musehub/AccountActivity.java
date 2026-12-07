package id.gegevision.musehub;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.ValueCallback;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Jendela satu akun Muse. Subclass per slot hanya menyebut nomor slotnya;
 * proses + profil WebView-nya ditentukan manifest + HubApplication. Nama
 * tampilan akun datang dari roster lewat extra intent "nama_tampilan".
 * Login dilakukan user sendiri di dalam WebView ini — aplikasi tidak
 * pernah menyentuh kata sandi.
 */
public abstract class AccountActivity extends Activity implements AccountRuntime.Host {

    public static final String EXTRA_NAMA = "nama_tampilan";
    public static final String EXTRA_SLOT = "nomor_slot";
    /** Extra Broadcast (Task 4): id job + mode tersembunyi. */
    public static final String EXTRA_BROADCAST_JOB = "broadcast_job";
    public static final String EXTRA_BROADCAST_HIDDEN = "broadcast_tersembunyi";
    /**
     * Aksi COOL (Task 8): dinginkan slot ini — `AccountRuntime.cool()`
     * lalu `finish()`. Dikirim Beranda (tombol Tutup seksi Sesi /
     * prune warm-cap 3) ke activity slot itu; `EXTRA_SLOT` dibawa
     * supaya activity bisa memastikan intent ini memang untuk slotnya.
     */
    public static final String ACTION_COOL = "id.gegevision.musehub.COOL";

    protected abstract int slot();

    private static final int REQ_FILE = 41;
    private static final int REQ_MIC = 42;

    private FrameLayout root;
    private FrameLayout webContainer;
    private WebView popup;
    private ValueCallback<Uri[]> fileCallback;

    // ---- pita bel ruang obrolan (v1.4.0) ----
    private LinearLayout pitaBel;
    private TextView pitaJudul;
    private TextView pitaIsi;
    private String namaTampilanAkun = "";
    private int nomorSlotAkun = 0;
    private RuangObrolan.Bel belAktif = null;
    private String modeAwal = "";
    private final android.os.Handler handlerBel =
            new android.os.Handler(android.os.Looper.getMainLooper());

    // ---- Broadcast mode tersembunyi (Task 4) ----
    private boolean broadcastTersembunyi = false;
    private String broadcastJobId = null;
    private boolean broadcastSudahJalan = false;
    private final android.os.Handler handlerBroadcast =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable jajakBel = new Runnable() {
        @Override
        public void run() {
            // Tema/bahasa dipilih di Pengaturan (proses utama) — proses
            // akun membaca ulang preferensi berkala dan membangun ulang
            // chrome-nya sendiri bila mode berubah.
            Tema.muat(AccountActivity.this);
            if (!Tema.tandaMode().equals(modeAwal)) {
                recreate();
                return;
            }
            cekBel();
            handlerBel.postDelayed(this, 5000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Intent COOL (Task 8): dinginkan slot ini TANPA membangun UI —
        // cool() + finish() sebelum WebView sempat ditempel ulang atau
        // prober sempat jalan. `pasangKonteks` dulu supaya cool() punya
        // konteks berkas untuk menghapus entri hangat (dan supaya
        // prober yang sempat dinyalakan langsung dihentikan cool()).
        if (intentCoolUntukSlotSaya(getIntent())) {
            AccountRuntime.get().pasangKonteks(getApplicationContext(), slot());
            AccountRuntime.get().cool();
            finish();
            return;
        }
        // Chrome mengikuti shell desktop + tema aktif: bar --panel,
        // halaman --bg (token berganti sesuai mode di Tema).
        Tema.muat(this);
        modeAwal = Tema.tandaMode();
        Tema.aturBar(this, Tema.PANEL);

        String namaTampilan = getIntent() != null
                ? getIntent().getStringExtra(EXTRA_NAMA) : null;
        if (namaTampilan == null || namaTampilan.trim().isEmpty()) {
            namaTampilan = "Slot " + slot();
        }
        final int nomorSlot = slot();
        namaTampilanAkun = namaTampilan;
        nomorSlotAkun = nomorSlot;

        root = new FrameLayout(this);
        root.setBackgroundColor(Tema.BG);

        LinearLayout kolom = new LinearLayout(this);
        kolom.setOrientation(LinearLayout.VERTICAL);
        root.addView(kolom, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Bilah atas ala shell desktop: latar --panel, garis bawah --line.
        // Isi: tombol kembali (.btn.small), avatar piksel akun (aksennya),
        // nama akun 14sp/600 --txt, tombol Muat ulang (.btn.small) di kanan.
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Tema.PANEL);
        bar.setPadding(dp(12), 0, dp(12), 0);
        kolom.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));

        TextView kembali = Tema.tombolKecil(this, "‹");
        kembali.setTextSize(17);
        kembali.setPadding(dp(9), dp(2), dp(9), dp(4));
        kembali.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onBackPressed();
            }
        });
        bar.addView(kembali, new LinearLayout.LayoutParams(dp(34), dp(30)));

        Roster.Entri entriRoster = Roster.muat(this).cari(nomorSlot);
        int warnaAkun = entriRoster != null
                ? entriRoster.warna : Slot.warnaUntuk(nomorSlot);
        PixelAvatarView avatar = new PixelAvatarView(this);
        avatar.setAkun(namaTampilan, warnaAkun,
                Slot.warnaTerangUntukWarna(warnaAkun));
        LinearLayout.LayoutParams lpAvatar = new LinearLayout.LayoutParams(dp(28), dp(28));
        lpAvatar.leftMargin = dp(10);
        bar.addView(avatar, lpAvatar);

        TextView judul = new TextView(this);
        judul.setText(namaTampilan);
        judul.setTextColor(Tema.TXT);
        judul.setTextSize(14);
        judul.setTypeface(judul.getTypeface(), android.graphics.Typeface.BOLD);
        judul.setSingleLine(true);
        judul.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lpJudul = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpJudul.leftMargin = dp(9);
        bar.addView(judul, lpJudul);

        TextView muatUlang = Tema.tombolKecil(this, Bahasa.t("muatUlang"));
        muatUlang.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AccountRuntime.get().reload();
            }
        });
        bar.addView(muatUlang);

        // Garis pemisah 1dp --line di bawah bilah.
        View garis = new View(this);
        garis.setBackgroundColor(Tema.LINE);
        kolom.addView(garis, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));

        // Pita bel Ruang Obrolan (v1.4.0): muncul bila ada bel tertunda
        // untuk slot ini — konteks pesan dari ruang ditampilkan di sini,
        // di jendela akunnya sendiri. Tersembunyi bila antrean kosong.
        pitaBel = new LinearLayout(this);
        pitaBel.setOrientation(LinearLayout.VERTICAL);
        pitaBel.setBackgroundColor(Tema.PANEL2);
        pitaBel.setPadding(dp(14), dp(10), dp(14), dp(10));
        pitaBel.setVisibility(View.GONE);
        kolom.addView(pitaBel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        pitaJudul = new TextView(this);
        pitaJudul.setTextColor(Tema.TXT);
        pitaJudul.setTextSize(12.5f);
        pitaJudul.setTypeface(pitaJudul.getTypeface(), android.graphics.Typeface.BOLD);
        pitaBel.addView(pitaJudul);

        pitaIsi = new TextView(this);
        pitaIsi.setTextColor(Tema.TXT);
        pitaIsi.setTextSize(13);
        pitaIsi.setLineSpacing(0, 1.45f);
        LinearLayout.LayoutParams lpIsi = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpIsi.topMargin = dp(3);
        pitaBel.addView(pitaIsi, lpIsi);

        LinearLayout barisTombol = new LinearLayout(this);
        barisTombol.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lpBarisTombol = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpBarisTombol.topMargin = dp(8);
        pitaBel.addView(barisTombol, lpBarisTombol);

        TextView balas = Tema.tombolKecil(this, Bahasa.t("balasDiRuang"));
        balas.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                balasBel();
            }
        });
        barisTombol.addView(balas);

        TextView tutup = Tema.tombolKecil(this, Bahasa.t("tutup"));
        LinearLayout.LayoutParams lpTutup = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpTutup.leftMargin = dp(8);
        tutup.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tutupBel();
            }
        });
        barisTombol.addView(tutup, lpTutup);

        View garisBel = new View(this);
        garisBel.setBackgroundColor(Tema.LINE);
        kolom.addView(garisBel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));

        webContainer = new FrameLayout(this);
        kolom.addView(webContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Prober status/kuota runtime butuh konteks aplikasi + nomor slot
        // proses ini — pasang sebelum WebView diambil/dibuat.
        AccountRuntime.get().pasangKonteks(getApplicationContext(), nomorSlot);
        WebView wv = AccountRuntime.get().obtain(this, this);
        webContainer.addView(wv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);

        // Mode tersembunyi Broadcast (Task 4): intent membawa job + hidden.
        // Activity ini mengirim dari WebView-nya sendiri, menulis hasil
        // ke berkas job, lalu finish() sendiri — tanpa animasi (flag dari
        // BroadcastActivity) dan tanpa interaksi user.
        if (getIntent() != null
                && getIntent().getBooleanExtra(EXTRA_BROADCAST_HIDDEN, false)) {
            broadcastTersembunyi = true;
            broadcastJobId = getIntent().getStringExtra(EXTRA_BROADCAST_JOB);
            jalankanBroadcastTersembunyi();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        // Intent COOL (Task 8): slot singleTop yang activity-nya sudah
        // hidup menerima COOL di sini. Jangan ganggu kirim Broadcast
        // tersembunyi yang sedang berjalan di activity ini — cool()
        // sendiri juga menolak bila job sedang mengirim untuk slot ini.
        if (intentCoolUntukSlotSaya(intent)) {
            if (broadcastTersembunyi) return;
            AccountRuntime.get().cool();
            finish();
            return;
        }
        // Slot singleTop: bila Broadcast meluncurkan slot yang activity-nya
        // sudah hidup, onCreate tidak jalan lagi — tangkap job di sini.
        if (intent != null && intent.getBooleanExtra(EXTRA_BROADCAST_HIDDEN, false)) {
            broadcastTersembunyi = true;
            broadcastJobId = intent.getStringExtra(EXTRA_BROADCAST_JOB);
            broadcastSudahJalan = false;
            jalankanBroadcastTersembunyi();
        }
    }

    /** True bila intent ini aksi COOL yang ditujukan ke slot activity ini. */
    private boolean intentCoolUntukSlotSaya(Intent intent) {
        if (intent == null || !ACTION_COOL.equals(intent.getAction())) return false;
        int target = intent.getIntExtra(EXTRA_SLOT, slot());
        return target == slot();
    }

    /**
     * Mode tersembunyi Broadcast: tunggu WebView selesai memuat (poll
     * 1 detik, maks 30 detik — halaman dingin butuh waktu; detect
     * KirimOtomatis sendiri hanya mengulang 34 kali), lalu kirim teks
     * job lewat AccountRuntime.kirimPesan(). Hasil ditulis ke berkas
     * job (kecuali job sudah dibatalkan — tulisHasil juga menolak
     * menimpa hasil terminal), lalu activity finish() sendiri.
     * Bila job tidak ditemukan, langsung finish tanpa menulis apa pun.
     */
    private void jalankanBroadcastTersembunyi() {
        if (broadcastSudahJalan) return;
        broadcastSudahJalan = true;
        final long mulai = System.currentTimeMillis();
        handlerBroadcast.postDelayed(new Runnable() {
            @Override
            public void run() {
                boolean siap = AccountRuntime.get().webViewSiap();
                boolean habisWaktu =
                        System.currentTimeMillis() - mulai > 30_000L;
                if (!siap && !habisWaktu) {
                    handlerBroadcast.postDelayed(this, 1000L);
                    return;
                }
                kirimBroadcastSekarang();
            }
        }, 1000L);
    }

    private void kirimBroadcastSekarang() {
        if (broadcastJobId == null || broadcastJobId.isEmpty()) {
            finish();
            return;
        }
        final BroadcastJob job = BroadcastJob.baca(
                getApplicationContext().getFilesDir(), broadcastJobId);
        if (job == null || job.cancelled) {
            finish();
            return;
        }
        AccountRuntime.get().kirimPesan(job.text,
                new KirimOtomatis.Callback() {
                    @Override
                    public void hasil(boolean ok, String via, String alasan) {
                        BroadcastJob segar = BroadcastJob.baca(
                                getApplicationContext().getFilesDir(),
                                broadcastJobId);
                        if (segar != null && !segar.cancelled) {
                            segar.tulisHasil(slot(), ok, via, alasan);
                            segar.simpan(getApplicationContext().getFilesDir());
                        }
                        finish();
                    }
                });
    }

    @Override
    protected void onResume() {
        super.onResume();
        Tema.muat(this);
        if (!Tema.tandaMode().equals(modeAwal)) {
            recreate();
            return;
        }
        // Mode tersembunyi Broadcast: tidak ada pita bel / jajak berkala —
        // activity ini hanya mengirim lalu finish() sendiri.
        if (broadcastTersembunyi) return;
        cekBel();
        handlerBel.removeCallbacks(jajakBel);
        handlerBel.postDelayed(jajakBel, 5000L);
    }

    @Override
    protected void onPause() {
        handlerBel.removeCallbacks(jajakBel);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        AccountRuntime.get().release(this);
        super.onDestroy();
    }

    // ---- bel Ruang Obrolan (v1.4.0) ----

    /**
     * Periksa antrean bel slot ini (berkas bersama RuangObrolan). Bel
     * tertua ditampilkan sebagai pita konteks di atas WebView; pertama
     * kali sebuah bel ditampilkan, satu catatan ditulis ke umpan ruang
     * ("<akun> membuka bel dari <pengirim>") supaya rantainya terlihat.
     */
    private void cekBel() {
        if (pitaBel == null || nomorSlotAkun <= 0) return;
        java.util.List<RuangObrolan.Bel> antrean =
                RuangObrolan.belTertunda(getApplicationContext(), nomorSlotAkun);
        if (antrean.isEmpty()) {
            belAktif = null;
            pitaBel.setVisibility(View.GONE);
            return;
        }
        RuangObrolan.Bel b = antrean.get(0);
        if (belAktif == null || !belAktif.id.equals(b.id)) {
            belAktif = b;
            pitaJudul.setText(Bahasa.t("pitaJudul")
                    .replace("{nama}", b.dariNama)
                    .replace("{n}", String.valueOf(b.ronde)));
            pitaIsi.setText(RuangObrolan.teksAntar(b));
            if (RuangObrolan.tandaiTerlihat(
                    getApplicationContext(), nomorSlotAkun, b.id)) {
                RuangObrolan.Pesan c = new RuangObrolan.Pesan();
                c.id = RuangObrolan.idBaru("c");
                c.ts = System.currentTimeMillis();
                c.jenis = RuangObrolan.JENIS_CATATAN;
                c.dariSlot = nomorSlotAkun;
                c.dariNama = namaTampilanAkun;
                c.teks = Bahasa.t("catatanBukaBel")
                        .replace("{akun}", namaTampilanAkun)
                        .replace("{dari}", b.dariNama);
                RuangObrolan.tulisPesan(getApplicationContext(), c);
            }
        }
        pitaBel.setVisibility(View.VISIBLE);
    }

    /** Balas bel: konsumsi bel ini, buka Ruang Obrolan sebagai akun ini
     *  dengan konteks rantai bel (ronde + rantai diteruskan). */
    private void balasBel() {
        if (belAktif == null) return;
        RuangObrolan.Bel b = belAktif;
        RuangObrolan.konsumsiBel(getApplicationContext(), nomorSlotAkun, b.id);
        belAktif = null;
        pitaBel.setVisibility(View.GONE);
        Intent intent = new Intent(this, RuangActivity.class);
        intent.putExtra(RuangActivity.EXTRA_PENGIRIM_SLOT, nomorSlotAkun);
        intent.putExtra(RuangActivity.EXTRA_BALAS_BEL, b.id);
        intent.putExtra(RuangActivity.EXTRA_BALAS_RONDE, b.ronde);
        intent.putExtra(RuangActivity.EXTRA_BALAS_RANTAI, b.rantai);
        intent.putExtra(RuangActivity.EXTRA_BALAS_PESAN, b.pesanId);
        intent.putExtra(RuangActivity.EXTRA_BALAS_DARI, b.dariNama);
        startActivity(intent);
    }

    /** Tutup bel tanpa membalas: konsumsi, lalu tampilkan bel berikutnya
     *  di antrean bila ada. */
    private void tutupBel() {
        if (belAktif == null) return;
        RuangObrolan.konsumsiBel(getApplicationContext(), nomorSlotAkun, belAktif.id);
        belAktif = null;
        cekBel();
    }

    @Override
    public void onBackPressed() {
        if (popup != null) {
            hidePopup(popup);
            return;
        }
        if (AccountRuntime.get().handleBack()) return;
        super.onBackPressed();
    }

    // ---- AccountRuntime.Host ----

    @Override
    public void showPopup(WebView p) {
        popup = p;
        root.addView(p, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    @Override
    public void hidePopup(WebView p) {
        if (p.getParent() instanceof ViewGroup) {
            ((ViewGroup) p.getParent()).removeView(p);
        }
        try {
            p.destroy();
        } catch (Throwable ignored) {
        }
        if (popup == p) popup = null;
    }

    @Override
    public void openFileChooser(ValueCallback<Uri[]> callback) {
        if (fileCallback != null) fileCallback.onReceiveValue(null);
        fileCallback = callback;
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(Intent.createChooser(intent, "Pilih berkas"), REQ_FILE);
        } catch (Throwable t) {
            fileCallback = null;
            callback.onReceiveValue(null);
        }
    }

    @Override
    public void requestMicPermission() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE && fileCallback != null) {
            Uri[] hasil = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                hasil = new Uri[]{data.getData()};
            }
            fileCallback.onReceiveValue(hasil);
            fileCallback = null;
        }
    }

    protected int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
