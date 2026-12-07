package id.gegevision.musehub;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Layar Broadcast (Task 4 ATM Musenatix): kirim satu pesan sebagai chat
 * BARU ke beberapa akun, berurutan, satu slot demi satu slot.
 *
 * Alur: teks + pilih slot -> job `broadcast/job-<id>.json` dibuat ->
 * untuk tiap target berurutan: tulis `mengirim` ke job, startActivity
 * slot dengan extra job + hidden (tanpa animasi); AccountActivity mode
 * tersembunyi memanggil AccountRuntime.kirimPesan() lalu menulis hasil
 * ke job dan finish() sendiri; activity ini mem-poll job tiap 1 detik
 * dan lanjut ke slot berikut. Job tersimpan di berkas — aplikasi mati
 * di tengah tidak menghilangkan jejak; buka ulang layar ini menawarkan
 * Lanjutkan untuk job yang belum selesai.
 *
 * Broadcast TIDAK menyentuh room chat: tidak membaca/menulis
 * `room-threads.json` maupun antrean bel ruang. Tiap kirim membuka
 * percakapan baru di akun target (navigasi ke home muse.ai — WebView
 * slot memang memuat https://muse.ai).
 *
 * Izin POST_NOTIFICATIONS diminta sekali saat layar ini pertama dibuka
 * (Notifikasi.mintaIzin — SATU tempat minta izin, dipakai ulang
 * Task 6). Tolak izin = Broadcast tetap jalan tanpa notifikasi progres;
 * dicatat di UI, bukan crash.
 */
public class BroadcastActivity extends Activity {

    // ---- preset chip (teks verbatim, Global Constraints rencana) ----
    public static final String PRESET_TALK_LABEL = "Cek Muse Talk";
    public static final String PRESET_TALK_TEXT = "Cek Muse Talk ya, ada pesan baru di sana.";
    public static final String PRESET_PROGRESS_LABEL = "Lapor Progres";
    public static final String PRESET_PROGRESS_TEXT = "Lapor progres terakhir kamu di Muse Talk ya.";
    public static final String PRESET_STOCK_LABEL = "Cek Stok";
    public static final String PRESET_STOCK_TEXT = "Cek Stok Konten ya, ada yang nunggu ACC owner.";

    /** Slot yang hasilnya tak kunjung terminal dianggap gagal (KirimOtomatis
     *  maks 60 detik + tunggu halaman dingin di slot; pengaman macet). */
    public static final long TIMEOUT_SLOT_MS = 120_000L;
    private static final long JEDA_POLL_MS = 1000L;

    private static final String PREFS = "broadcast";
    private static final String KUNCI_IZIN_DIMINTA = "izin_diminta";
    private static final String KUNCI_IZIN_DIPUTUSKAN = "izin_diputuskan";

    private Roster roster;
    private EditText teksPesan;
    private TextView tombolKirim;
    private TextView tombolBatal;
    private TextView teksProgres;
    private TextView teksRingkasan;
    private TextView teksCatatanIzin;
    private TextView tombolLanjutkan;
    private LinearLayout daftarSlot;
    private LinearLayout daftarHasil;
    private final Map<Integer, CheckBox> centang = new LinkedHashMap<>();

    private BroadcastJob job = null;
    private int indeksTarget = 0;
    private boolean berjalan = false;
    private long waktuMulaiSlot = 0;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            if (!berjalan) return;
            pollSekali();
            if (berjalan) handler.postDelayed(this, JEDA_POLL_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Tema.muat(this);
        Tema.aturBar(this, Tema.BG);
        roster = Roster.muat(this);

        // Minta izin notifikasi sekali, saat pertama kali Broadcast dibuka.
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (prefs.getBoolean(KUNCI_IZIN_DIMINTA, false)
                && !Notifikasi.izinAda(this)) {
            // Migrasi: izin sudah pernah diminta di sesi/build sebelumnya
            // dan masih ditolak — keputusan itu sudah terjadi (tidak ada
            // dialog yang masih terbuka saat onCreate baru berjalan),
            // jadi catatan "izin ditolak" boleh tampil.
            prefs.edit().putBoolean(KUNCI_IZIN_DIPUTUSKAN, true).apply();
        }
        if (!prefs.getBoolean(KUNCI_IZIN_DIMINTA, false)) {
            prefs.edit().putBoolean(KUNCI_IZIN_DIMINTA, true).apply();
            Notifikasi.mintaIzin(this);
        }

        bangunUi();
        segarkanLanjutkan();
        segarkanHasil();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!berjalan) {
            roster = Roster.muat(this);
            segarkanLanjutkan();
        }
        segarkanCatatanIzin();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(poll);
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == Notifikasi.REQ_NOTIF) {
            // Baru SESUDAH user menjawab dialog izin, catatan "izin
            // ditolak" boleh tampil — menampilkannya selagi dialog masih
            // terbuka adalah klaim prematur (temuan QC live Task 4).
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putBoolean(KUNCI_IZIN_DIPUTUSKAN, true).apply();
            segarkanCatatanIzin();
        }
    }

    // ================= UI =================

    private void bangunUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Tema.BG);

        LinearLayout kolom = new LinearLayout(this);
        kolom.setOrientation(LinearLayout.VERTICAL);
        kolom.setPadding(dp(20), dp(16), dp(20), dp(28));
        scroll.addView(kolom);

        TextView kembali = Tema.tombolKecil(this, "‹ " + Bahasa.t("kembali"));
        kembali.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        LinearLayout barisKembali = new LinearLayout(this);
        barisKembali.setOrientation(LinearLayout.HORIZONTAL);
        barisKembali.addView(kembali);
        kolom.addView(barisKembali);

        TextView judul = new TextView(this);
        judul.setText(Bahasa.t("broadcast"));
        judul.setTextColor(Tema.TXT);
        judul.setTextSize(21);
        judul.setTypeface(judul.getTypeface(), android.graphics.Typeface.BOLD);
        kolom.addView(judul, marginAtas(12));

        TextView sub = new TextView(this);
        sub.setText(Bahasa.t("broadcastSub"));
        sub.setTextColor(Tema.SUB);
        sub.setTextSize(13);
        sub.setLineSpacing(0, 1.55f);
        kolom.addView(sub, marginAtas(6));

        teksPesan = new EditText(this);
        teksPesan.setHint(Bahasa.t("broadcastHint"));
        teksPesan.setTextColor(Tema.TXT);
        teksPesan.setTextSize(14);
        teksPesan.setMinLines(4);
        teksPesan.setGravity(Gravity.TOP);
        teksPesan.setBackground(Tema.latarPanel(this, 12));
        teksPesan.setPadding(dp(12), dp(10), dp(12), dp(10));
        teksPesan.setFilters(new InputFilter[]{
                new InputFilter.LengthFilter(BroadcastJob.MAX_TEXT)});
        kolom.addView(teksPesan, marginAtas(14));

        // 3 chip preset (teks verbatim rencana).
        LinearLayout barisChip = new LinearLayout(this);
        barisChip.setOrientation(LinearLayout.HORIZONTAL);
        kolom.addView(barisChip, marginAtas(10));
        barisChip.addView(chipPreset(PRESET_TALK_LABEL, PRESET_TALK_TEXT));
        barisChip.addView(chipPreset(PRESET_PROGRESS_LABEL, PRESET_PROGRESS_TEXT));
        barisChip.addView(chipPreset(PRESET_STOCK_LABEL, PRESET_STOCK_TEXT));

        TextView labelSlot = new TextView(this);
        labelSlot.setText(Bahasa.t("broadcastPilihAkun"));
        labelSlot.setTextColor(Tema.TXT);
        labelSlot.setTextSize(16);
        labelSlot.setTypeface(labelSlot.getTypeface(), android.graphics.Typeface.BOLD);
        kolom.addView(labelSlot, marginAtas(18));

        final CheckBox pilihSemua = new CheckBox(this);
        pilihSemua.setText(Bahasa.t("broadcastPilihSemua"));
        pilihSemua.setTextColor(Tema.TXT);
        pilihSemua.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                for (CheckBox c : centang.values()) c.setChecked(pilihSemua.isChecked());
                segarkanKirim();
            }
        });
        kolom.addView(pilihSemua, marginAtas(8));

        daftarSlot = new LinearLayout(this);
        daftarSlot.setOrientation(LinearLayout.VERTICAL);
        kolom.addView(daftarSlot, marginAtas(4));
        for (final Roster.Entri e : roster.daftar) {
            CheckBox c = new CheckBox(this);
            c.setText(e.nama + " · Slot " + e.slot);
            c.setTextColor(Tema.TXT);
            c.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    segarkanKirim();
                }
            });
            centang.put(e.slot, c);
            daftarSlot.addView(c);
        }
        if (roster.daftar.isEmpty()) {
            TextView kosong = new TextView(this);
            kosong.setText(Bahasa.t("broadcastTidakAdaAkun"));
            kosong.setTextColor(Tema.MUT);
            kosong.setTextSize(13);
            daftarSlot.addView(kosong);
        }

        // Baris Kirim + Batal.
        LinearLayout barisAksi = new LinearLayout(this);
        barisAksi.setOrientation(LinearLayout.HORIZONTAL);
        kolom.addView(barisAksi, marginAtas(16));

        tombolKirim = Tema.tombol(this, Bahasa.t("broadcastKirim"), true);
        tombolKirim.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mulaiKirim();
            }
        });
        barisAksi.addView(tombolKirim, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        tombolBatal = Tema.tombol(this, Bahasa.t("batal"), false);
        LinearLayout.LayoutParams lpBatal = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpBatal.leftMargin = dp(10);
        tombolBatal.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                batalkan();
            }
        });
        barisAksi.addView(tombolBatal, lpBatal);

        teksProgres = new TextView(this);
        teksProgres.setTextColor(Tema.SUB);
        teksProgres.setTextSize(13);
        kolom.addView(teksProgres, marginAtas(12));

        teksRingkasan = new TextView(this);
        teksRingkasan.setTextColor(Tema.TXT);
        teksRingkasan.setTextSize(14);
        teksRingkasan.setTypeface(teksRingkasan.getTypeface(), android.graphics.Typeface.BOLD);
        kolom.addView(teksRingkasan, marginAtas(4));

        // Hasil per slot.
        daftarHasil = new LinearLayout(this);
        daftarHasil.setOrientation(LinearLayout.VERTICAL);
        kolom.addView(daftarHasil, marginAtas(8));

        // Tombol Lanjutkan (hanya bila ada job lama belum selesai).
        tombolLanjutkan = Tema.tombol(this, Bahasa.t("broadcastLanjutkan"), false);
        tombolLanjutkan.setVisibility(View.GONE);
        tombolLanjutkan.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                lanjutkanJobLama();
            }
        });
        kolom.addView(tombolLanjutkan, marginAtas(16));

        // Catatan izin notifikasi (hanya tampil bila izin ditolak).
        teksCatatanIzin = new TextView(this);
        teksCatatanIzin.setTextColor(Tema.WARN_T);
        teksCatatanIzin.setTextSize(12.5f);
        teksCatatanIzin.setVisibility(View.GONE);
        kolom.addView(teksCatatanIzin, marginAtas(12));

        // Pantau isi teks supaya Kirim ikut teks kosong/tidak.
        teksPesan.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {
            }

            @Override
            public void onTextChanged(CharSequence s, int st, int b, int c) {
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
                segarkanKirim();
            }
        });

        segarkanKirim();
        setContentView(scroll);
    }

    private TextView chipPreset(String label, final String teks) {
        TextView chip = Tema.tombolKecil(this, label);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        chip.setLayoutParams(lp);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                teksPesan.setText(teks);
                teksPesan.setSelection(teksPesan.getText().length());
                segarkanKirim();
            }
        });
        return chip;
    }

    // ================= penggerak job =================

    private List<Integer> targetTerpilih() {
        List<Integer> hasil = new ArrayList<>();
        for (Roster.Entri e : roster.daftar) {
            CheckBox c = centang.get(e.slot);
            if (c != null && c.isChecked()) hasil.add(e.slot);
        }
        return hasil;
    }

    private void segarkanKirim() {
        if (tombolKirim == null) return;
        String teks = teksPesan == null ? "" : teksPesan.getText().toString().trim();
        boolean boleh = !berjalan && !teks.isEmpty() && !targetTerpilih().isEmpty();
        tombolKirim.setEnabled(boleh);
        tombolKirim.setAlpha(boleh ? 1f : 0.45f);
        if (tombolBatal != null) {
            tombolBatal.setEnabled(berjalan);
            tombolBatal.setAlpha(berjalan ? 1f : 0.45f);
        }
    }

    private void mulaiKirim() {
        if (berjalan) return;
        String teks = teksPesan.getText().toString().trim();
        List<Integer> target = targetTerpilih();
        if (teks.isEmpty() || target.isEmpty()) return;
        job = BroadcastJob.baru(BroadcastJob.idBaru(), teks, target);
        job.simpan(getFilesDir());
        indeksTarget = 0;
        berjalan = true;
        tombolLanjutkan.setVisibility(View.GONE);
        segarkanKirim();
        segarkanHasil();
        luncurkanBerikutnya();
        handler.removeCallbacks(poll);
        handler.postDelayed(poll, JEDA_POLL_MS);
    }

    /** Lanjutkan job lama yang belum selesai (dari tombol Lanjutkan). */
    private void lanjutkanJobLama() {
        if (berjalan) return;
        List<BroadcastJob> belum = BroadcastJob.belumSelesai(getFilesDir());
        if (belum.isEmpty()) return;
        job = belum.get(0);
        // Teks job lama ditampilkan lagi supaya user tahu isinya.
        teksPesan.setText(job.text);
        // Centang ulang target yang belum terminal.
        for (Map.Entry<Integer, CheckBox> e : centang.entrySet()) {
            e.getValue().setChecked(job.targets.contains(e.getKey())
                    && !BroadcastJob.terminal(job.statusSlot(e.getKey())));
        }
        indeksTarget = indeksPertamaBelumTerminal();
        berjalan = true;
        tombolLanjutkan.setVisibility(View.GONE);
        segarkanKirim();
        segarkanHasil();
        luncurkanBerikutnya();
        handler.removeCallbacks(poll);
        handler.postDelayed(poll, JEDA_POLL_MS);
    }

    private int indeksPertamaBelumTerminal() {
        if (job == null) return 0;
        for (int i = 0; i < job.targets.size(); i++) {
            if (!BroadcastJob.terminal(job.statusSlot(job.targets.get(i)))) return i;
        }
        return job.targets.size();
    }

    /** Luncurkan slot target saat ini (mode tersembunyi), atau selesaikan job. */
    private void luncurkanBerikutnya() {
        if (job == null) return;
        if (indeksTarget >= job.targets.size()) {
            selesaikanJob();
            return;
        }
        int slot = job.targets.get(indeksTarget);
        // Lewati target yang sudah terminal (kasus Lanjutkan).
        if (BroadcastJob.terminal(job.statusSlot(slot))) {
            indeksTarget++;
            luncurkanBerikutnya();
            return;
        }
        job.tandaiMengirim(slot);
        job.simpan(getFilesDir());
        waktuMulaiSlot = System.currentTimeMillis();
        segarkanHasil();
        Notifikasi.progresBroadcast(this, job.id,
                job.ringkasan().selesai, job.targets.size());

        Class<? extends AccountActivity> kelas = Slot.kelasUntuk(slot);
        if (kelas == null) {
            job.tulisHasil(slot, false, null, "not-sent");
            job.simpan(getFilesDir());
            indeksTarget++;
            luncurkanBerikutnya();
            return;
        }
        Roster.Entri e = roster.cari(slot);
        Intent intent = new Intent(this, kelas);
        intent.putExtra(AccountActivity.EXTRA_NAMA, e != null ? e.nama : "Slot " + slot);
        intent.putExtra(AccountActivity.EXTRA_SLOT, slot);
        intent.putExtra(AccountActivity.EXTRA_BROADCAST_JOB, job.id);
        intent.putExtra(AccountActivity.EXTRA_BROADCAST_HIDDEN, true);
        intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
        try {
            startActivity(intent);
        } catch (Throwable t) {
            job.tulisHasil(slot, false, null, "not-sent");
            job.simpan(getFilesDir());
            indeksTarget++;
            luncurkanBerikutnya();
        }
    }

    /** Satu putaran poll: baca job dari berkas, maju bila slot kini terminal. */
    private void pollSekali() {
        if (job == null || !berjalan) return;
        BroadcastJob segar = BroadcastJob.baca(getFilesDir(), job.id);
        if (segar != null) job = segar;
        if (indeksTarget >= job.targets.size()) {
            selesaikanJob();
            return;
        }
        int slot = job.targets.get(indeksTarget);
        String status = job.statusSlot(slot);
        if (BroadcastJob.terminal(status)) {
            indeksTarget++;
            segarkanHasil();
            Notifikasi.progresBroadcast(this, job.id,
                    job.ringkasan().selesai, job.targets.size());
            luncurkanBerikutnya();
            return;
        }
        // Pengaman macet: slot tak kunjung menulis hasil.
        if (System.currentTimeMillis() - waktuMulaiSlot > TIMEOUT_SLOT_MS) {
            job.tulisHasil(slot, false, null, "not-sent");
            job.simpan(getFilesDir());
            indeksTarget++;
            segarkanHasil();
            luncurkanBerikutnya();
            return;
        }
        segarkanHasil();
    }

    private void selesaikanJob() {
        berjalan = false;
        handler.removeCallbacks(poll);
        if (job != null) {
            Notifikasi.batalkanProgres(this, job.id);
        }
        segarkanKirim();
        segarkanHasil();
        segarkanLanjutkan();
    }

    /** Batal: sisa slot ditandai dibatalkan; slot yang sedang mengirim
     *  tidak ditimpa lagi (AccountActivity memeriksa cancelled sebelum
     *  menulis hasil). PENTING: baca ulang job dari berkas dulu — job
     *  di memori bisa tertinggal 1 detik dari berkas (poll 1 detik),
     *  dan tanpa baca ulang ini batal() bisa menimpa hasil terminal
     *  yang baru ditulis slot (mis. gagal/login) menjadi dibatalkan
     *  (temuan live Task 4, 7 Des 2026). */
    private void batalkan() {
        if (job == null || !berjalan) return;
        berjalan = false;
        handler.removeCallbacks(poll);
        BroadcastJob segar = BroadcastJob.baca(getFilesDir(), job.id);
        if (segar != null) job = segar;
        job.batal();
        job.simpan(getFilesDir());
        Notifikasi.batalkanProgres(this, job.id);
        segarkanKirim();
        segarkanHasil();
        segarkanLanjutkan();
    }

    // ================= tampilan hasil =================

    private void segarkanHasil() {
        if (daftarHasil == null) return;
        daftarHasil.removeAllViews();
        if (job == null) {
            if (teksProgres != null) teksProgres.setText("");
            if (teksRingkasan != null) teksRingkasan.setText("");
            return;
        }
        BroadcastJob.Ringkasan r = job.ringkasan();
        teksProgres.setText(Bahasa.t("broadcastProgres")
                .replace("{a}", String.valueOf(r.selesai))
                .replace("{b}", String.valueOf(r.total)));
        if (job.selesai()) {
            teksRingkasan.setText(Bahasa.t("broadcastRingkasan")
                    .replace("{total}", String.valueOf(r.total))
                    .replace("{ok}", String.valueOf(r.ok))
                    .replace("{gagal}", String.valueOf(r.gagal)));
        } else {
            teksRingkasan.setText("");
        }
        for (Integer slot : job.targets) {
            Roster.Entri e = roster.cari(slot);
            String nama = e != null ? e.nama : "Slot " + slot;
            TextView baris = new TextView(this);
            baris.setText(nama + " — " + teksStatusSlot(slot));
            baris.setTextColor(Tema.TXT);
            baris.setTextSize(13.5f);
            baris.setPadding(0, dp(3), 0, dp(3));
            daftarHasil.addView(baris);
        }
    }

    private String teksStatusSlot(int slot) {
        String st = job.statusSlot(slot);
        if (BroadcastJob.STATUS_OK.equals(st)) {
            return Bahasa.t("broadcastTerkirim")
                    + " (" + job.viaSlot(slot) + ")";
        }
        if (BroadcastJob.STATUS_GAGAL.equals(st)) {
            return Bahasa.t("broadcastGagal") + ": " + job.alasanSlot(slot);
        }
        if (BroadcastJob.STATUS_MENGIRIM.equals(st)) return Bahasa.t("broadcastMengirim");
        if (BroadcastJob.STATUS_DIBATALKAN.equals(st)) return Bahasa.t("broadcastDibatalkan");
        return Bahasa.t("broadcastMenunggu");
    }

    private void segarkanLanjutkan() {
        if (tombolLanjutkan == null) return;
        if (berjalan) {
            tombolLanjutkan.setVisibility(View.GONE);
            return;
        }
        List<BroadcastJob> belum = BroadcastJob.belumSelesai(getFilesDir());
        if (belum.isEmpty()) {
            tombolLanjutkan.setVisibility(View.GONE);
            return;
        }
        BroadcastJob lama = belum.get(0);
        BroadcastJob.Ringkasan r = lama.ringkasan();
        tombolLanjutkan.setText(Bahasa.t("broadcastLanjutkan")
                + " (" + r.selesai + "/" + r.total + ")");
        tombolLanjutkan.setVisibility(View.VISIBLE);
    }

    private void segarkanCatatanIzin() {
        if (teksCatatanIzin == null) return;
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        // Tampil hanya bila user SUDAH menjawab dialog izin (di sesi ini
        // atau sesi sebelumnya) dan jawabannya menolak — bukan selagi
        // dialog masih terbuka.
        boolean diputuskan = prefs.getBoolean(KUNCI_IZIN_DIPUTUSKAN, false);
        if (diputuskan && !Notifikasi.izinAda(this)) {
            teksCatatanIzin.setText(Bahasa.t("broadcastTanpaIzin"));
            teksCatatanIzin.setVisibility(View.VISIBLE);
        } else {
            teksCatatanIzin.setVisibility(View.GONE);
        }
    }

    private LinearLayout.LayoutParams marginAtas(int dpVal) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(dpVal);
        return lp;
    }

    private int dp(int v) {
        return Tema.dp(this, v);
    }
}
