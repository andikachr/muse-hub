package id.gegevision.musehub;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

/**
 * Notifikasi sistem Muse Hub (Task 4: dibuat MINIMAL di sini).
 *
 * Hanya framework Android — TANPA androidx (dilarang di proyek ini,
 * lihat PenyediaBerkas). Dipakai android.app.Notification.Builder
 * (API 26+: setChannelId) + NotificationManager.
 *
 * Antarmuka yang dibuat Task 4 (dipakai ulang Task 6 — SATU tempat
 * minta izin, jangan ada peminta izin kedua):
 * - {@link #KANAL_AKUN} — kanal "Akun Muse" (dipakai juga Task 6).
 * - {@link #progresBroadcast(Context, String, int, int)} — notifikasi
 *   progres Broadcast (ongoing, diperbarui tiap hasil).
 * - {@link #batalkanProgres(Context, String)} — cabut notifikasi progres.
 * - {@link #mintaIzin(Activity)} — minta izin POST_NOTIFICATIONS
 *   (targetSdk 34); mengembalikan true bila izin sudah ada / tidak
 *   diperlukan. Tolak izin = Broadcast tetap jalan tanpa notifikasi
 *   (bukan crash) — BroadcastActivity mencatatnya di UI.
 * - {@link #izinAda(Context)} — cek izin tanpa meminta.
 *
 * Antarmuka yang ditambahkan Task 6:
 * - {@link #bangunkanSlot(Context, int, String)} — satu notifikasi
 *   bangunkan per slot (judul nama akun, isi netral, ketuk → buka
 *   slot itu).
 * - {@link #bangunkanSemua(Context, java.util.List)} — loop slot
 *   login-`ya`, catat yang dilewati ("tidak" / "takjelas").
 * - {@link #idBangunkan(int)} — id notifikasi unik per slot
 *   (9200 + slot, di luar rentang progres 9100–9199).
 *
 * Antarmuka yang ditambahkan Task 12:
 * - {@link #pesanBaru(Context, int, String, String)} — satu
 *   notifikasi pesan baru per slot (judul nama akun, isi cuplikan
 *   balasan, ketuk → buka slot itu) + bunyi chime
 *   (`res/raw/chime.wav`, dua nada 880 Hz → 1320 Hz).
 * - {@link #idPesanBaru(int)} — id notifikasi unik per slot
 *   (9300 + slot, di luar rentang progres dan bangunkan).
 */
public final class Notifikasi {

    /** Kanal notifikasi per akun — nama "Akun Muse" (spesifikasi Task 6). */
    public static final String KANAL_AKUN = "acc_msgs";

    /** Kode request izin POST_NOTIFICATIONS. */
    public static final int REQ_NOTIF = 51;

    private Notifikasi() {
    }

    private static void pastikanKanal(Context ctx) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        try {
            NotificationManager nm =
                    (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (nm.getNotificationChannel(KANAL_AKUN) != null) return;
            NotificationChannel kanal = new NotificationChannel(
                    KANAL_AKUN, "Akun Muse",
                    NotificationManager.IMPORTANCE_DEFAULT);
            kanal.setDescription("Notifikasi akun Muse: progres Broadcast, "
                    + "bangunkan akun, dan pesan baru.");
            nm.createNotificationChannel(kanal);
        } catch (Throwable ignored) {
        }
    }

    /** Id notifikasi progres per job — stabil selama job itu berjalan. */
    private static int idProgres(String jobId) {
        int h = jobId == null ? 0 : jobId.hashCode();
        return 9100 + Math.floorMod(h, 100);
    }

    /**
     * Id notifikasi bangunkan per slot (Task 6): 9200 + slot, jadi
     * 9201–9212 untuk slot 1–12. Unik per slot TANPA hash — sengaja
     * tidak mengulangi pola progres di atas (9100 + floorMod(hash, 100),
     * review Task 4 minor M-7: dua job bisa bertabrakan). Rentangnya
     * juga di luar 9100–9199 sehingga tidak pernah menimpa notifikasi
     * progres Broadcast. Dibuat public supaya bisa diuji JVM
     * (`BangunkanTest`).
     */
    public static int idBangunkan(int slot) {
        return 9200 + slot;
    }

    /**
     * Id notifikasi pesan baru per slot (Task 12): 9300 + slot, jadi
     * 9301–9312 untuk slot 1–12. Unik per slot TANPA hash — pola yang
     * sama dengan {@link #idBangunkan(int)}. Rentangnya di luar
     * 9100–9199 (progres) dan 9200–9212 (bangunkan) sehingga
     * notifikasi pesan baru tidak pernah menimpa keduanya; pesan baru
     * ulang di slot yang sama menimpa notifikasinya sendiri.
     */
    public static int idPesanBaru(int slot) {
        return 9300 + slot;
    }

    /** True bila izin notifikasi sudah ada (atau tidak diperlukan di API < 33). */
    public static boolean izinAda(Context ctx) {
        if (ctx == null) return false;
        if (Build.VERSION.SDK_INT < 33) return true;
        return ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Minta izin POST_NOTIFICATIONS bila belum ada. Mengembalikan true
     * bila izin sudah ada (atau API < 33, tidak perlu izin). Bila
     * mengembalikan false, sistem menampilkan dialog izin; hasilnya
     * dibaca ulang pemanggil lewat {@link #izinAda(Context)}.
     * Dipanggil sekali saat Broadcast pertama dibuka (BroadcastActivity
     * mencatatnya di SharedPreferences) — Task 6 memakai helper yang
     * sama, bukan meminta izin sendiri.
     */
    public static boolean mintaIzin(Activity activity) {
        if (activity == null) return false;
        if (izinAda(activity)) return true;
        if (Build.VERSION.SDK_INT >= 33) {
            activity.requestPermissions(
                    new String[]{android.Manifest.permission.POST_NOTIFICATIONS},
                    REQ_NOTIF);
        }
        return false;
    }

    /**
     * Notifikasi progres Broadcast: "Broadcast 1/2". Ongoing selama job
     * berjalan; dicabut lewat {@link #batalkanProgres(Context, String)}
     * saat job selesai/batal. Tanpa izin, panggilan ini diam-diam tidak
     * menampilkan apa pun (SecurityException ditangkap).
     */
    public static void progresBroadcast(Context ctx, String jobId,
                                        int selesai, int total) {
        if (ctx == null || jobId == null) return;
        try {
            pastikanKanal(ctx);
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                b = new Notification.Builder(ctx, KANAL_AKUN);
            } else {
                b = new Notification.Builder(ctx);
            }
            b.setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("Broadcast " + selesai + "/" + total)
                    .setContentText("Mengirim pesan ke akun…")
                    .setProgress(total, selesai, false)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true);
            NotificationManager nm =
                    (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(idProgres(jobId), b.build());
        } catch (Throwable ignored) {
            // Tanpa izin / layanan mati: Broadcast tetap jalan, hanya
            // tanpa notifikasi progres (dicatat di UI BroadcastActivity).
        }
    }

    /** Cabut notifikasi progres satu job. */
    public static void batalkanProgres(Context ctx, String jobId) {
        if (ctx == null || jobId == null) return;
        try {
            NotificationManager nm =
                    (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(idProgres(jobId));
        } catch (Throwable ignored) {
        }
    }

    // ---- Bangunkan Semua (Task 6) ----

    /** Hasil satu kali Bangunkan Semua: yang terkirim + yang dilewati. */
    public static final class HasilBangunkan {
        /** Jumlah slot yang benar-benar dikirimi notifikasi. */
        public int terkirim = 0;
        /** Nomor slot yang dilewati (paralel dengan {@link #alasan}). */
        public java.util.List<Integer> dilewati =
                new java.util.ArrayList<Integer>();
        /**
         * Alasan tiap slot dilewati, paralel dengan {@link #dilewati}:
         * nilai login StatusAkun — "tidak" (terbukti belum login) atau
         * "takjelas" (status belum terbukti). Tidak ada alasan "muted":
         * Android tidak punya flag muted per slot (Roster/StatusAkun
         * tidak membawanya), jadi tidak ada yang dikecualikan atas
         * dasar itu — perbedaan platform dari desktop Task 5, bukan
         * cacat. Bila flag muted ditambahkan ke Roster suatu hari,
         * saringan itu masuk di {@link #bangunkanSemua} sini, sebelum
         * saringan login — sama seperti desktop.
         */
        public java.util.List<String> alasan =
                new java.util.ArrayList<String>();
    }

    /**
     * Satu notifikasi bangunkan untuk satu slot (Task 6): judul nama
     * akun, isi netral "Pesan baru di salah satu akun Muse" — tanpa
     * isi pesan apa pun. Ketuk notifikasi membuka activity slot itu
     * (`Slot.kelasUntuk(slot)` + extra `EXTRA_NAMA`/`EXTRA_SLOT`):
     * slot ditentukan kelas tujuannya, bukan dibaca ulang dari extra
     * di AccountActivity — tiap SlotNAccount sudah mengikat nomor
     * slotnya sendiri (`slot()`), jadi extra di sini hanya pelengkap
     * yang konsisten dengan jalur buka-akun Beranda. Id notifikasi
     * unik per slot ({@link #idBangunkan(int)}): bangunkan ulang slot
     * yang sama menimpa notifikasinya sendiri, tidak menumpuk.
     * Tanpa izin, panggilan ini diam-diam tidak menampilkan apa pun
     * (SecurityException ditangkap) — pemanggil (MainActivity) yang
     * memastikan izin dulu dan mencatat penolakan di UI.
     */
    public static void bangunkanSlot(Context ctx, int slot, String nama) {
        if (ctx == null) return;
        try {
            Class<? extends AccountActivity> kelas = Slot.kelasUntuk(slot);
            if (kelas == null) return;
            String tampil = nama == null || nama.trim().isEmpty()
                    ? "Slot " + slot : nama;
            pastikanKanal(ctx);
            Intent intent = new Intent(ctx, kelas);
            intent.putExtra(AccountActivity.EXTRA_NAMA, tampil);
            intent.putExtra(AccountActivity.EXTRA_SLOT, slot);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent ketuk = PendingIntent.getActivity(ctx, slot,
                    intent, PendingIntent.FLAG_UPDATE_CURRENT
                            | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                b = new Notification.Builder(ctx, KANAL_AKUN);
            } else {
                b = new Notification.Builder(ctx);
            }
            b.setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(tampil)
                    .setContentText(Bahasa.t("bangunkanIsi"))
                    .setContentIntent(ketuk)
                    .setAutoCancel(true);
            NotificationManager nm =
                    (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(idBangunkan(slot), b.build());
        } catch (Throwable ignored) {
            // Tanpa izin / layanan mati: tidak ada notifikasi untuk
            // slot ini; slot lain tetap dicoba oleh bangunkanSemua.
        }
    }

    /**
     * Bangunkan semua slot yang login-`ya` (Task 6): satu notifikasi
     * per slot via {@link #bangunkanSlot(Context, int, String)}.
     * Slot dengan login "tidak" atau "takjelas" dilewati + dicatat di
     * hasil (bukan dibangunkan diam-diam). Daftar slot datang dari
     * Roster pemanggil; status login dibaca dari StatusAkun per slot.
     * Cooldown TIDAK dicek di sini — itu urusan pemanggil (MainActivity
     * + Preferensi): pemanggil hanya menulis `wakeLastAt` bila
     * `terkirim > 0` (paritas desktop Task 5).
     */
    public static HasilBangunkan bangunkanSemua(
            Context ctx, java.util.List<Roster.Entri> daftar) {
        HasilBangunkan hasil = new HasilBangunkan();
        if (ctx == null || daftar == null) return hasil;
        for (Roster.Entri e : daftar) {
            if (e == null) continue;
            StatusAkun.Laporan lap = StatusAkun.baca(ctx, e.slot);
            if (StatusAkun.LOGIN_YA.equals(lap.login)) {
                bangunkanSlot(ctx, e.slot, e.nama);
                hasil.terkirim++;
            } else {
                hasil.dilewati.add(e.slot);
                hasil.alasan.add(lap.login);
            }
        }
        return hasil;
    }

    // ---- Pesan baru (Task 12) ----

    /**
     * Satu notifikasi pesan baru untuk satu slot (Task 12): judul nama
     * akun, isi cuplikan balasan (maks. 140 karakter, sudah dipangkas
     * JS; dipangkas ulang di sini untuk jaga-jaga), ketuk -> buka
     * slot itu (`Slot.kelasUntuk(slot)` + extra `EXTRA_NAMA` /
     * `EXTRA_SLOT`, pola yang sama dengan {@link #bangunkanSlot}).
     * Cuplikan kosong diganti teks netral "Pesan baru" — notifikasi
     * tidak pernah tampil tanpa isi. Id notifikasi unik per slot
     * ({@link #idPesanBaru(int)}).
     *
     * Sesudah notifikasi (berhasil maupun gagal karena izin), bunyi
     * chime dimainkan dari `res/raw/chime.wav` (dua nada 880 Hz ->
     * 1320 Hz, ±0,6 dtk) — bunyi adalah bagian dari peringatan ini,
     * bukan notifikasi terpisah; keduanya best-effort dan tidak
     * pernah melempar (pemanggilnya probe latar AccountRuntime).
     *
     * Gerbang (toggle aktif, jendela tidak tampil, cooldown lewat)
     * TIDAK dicek di sini — itu urusan pemanggil (AccountRuntime):
     * metode ini hanya mengirim + membunyikan bila dipanggil.
     */
    public static void pesanBaru(Context ctx, int slot, String nama,
                                 String snippet) {
        if (ctx == null) return;
        try {
            Class<? extends AccountActivity> kelas = Slot.kelasUntuk(slot);
            if (kelas == null) return;
            String tampil = nama == null || nama.trim().isEmpty()
                    ? "Slot " + slot : nama;
            pastikanKanal(ctx);
            Intent intent = new Intent(ctx, kelas);
            intent.putExtra(AccountActivity.EXTRA_NAMA, tampil);
            intent.putExtra(AccountActivity.EXTRA_SLOT, slot);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent ketuk = PendingIntent.getActivity(ctx, 300 + slot,
                    intent, PendingIntent.FLAG_UPDATE_CURRENT
                            | PendingIntent.FLAG_IMMUTABLE);
            String isi = snippet == null ? "" : snippet.trim();
            if (isi.isEmpty()) {
                isi = Bahasa.inggris() ? "New message" : "Pesan baru";
            }
            if (isi.length() > 140) isi = isi.substring(0, 140);
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                b = new Notification.Builder(ctx, KANAL_AKUN);
            } else {
                b = new Notification.Builder(ctx);
            }
            b.setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(tampil)
                    .setContentText(isi)
                    .setContentIntent(ketuk)
                    .setAutoCancel(true);
            NotificationManager nm =
                    (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(idPesanBaru(slot), b.build());
        } catch (Throwable ignored) {
            // Tanpa izin / layanan mati: tidak ada notifikasi untuk
            // slot ini — chime di bawah tetap dicoba (pemanggil sudah
            // memutuskan peringatan ini layak dibunyikan).
        }
        try {
            bunyiChime(ctx);
        } catch (Throwable ignored) {
        }
    }

    /** Mainkan chime sekali dari res/raw/chime.wav, lalu lepas player. */
    private static void bunyiChime(Context ctx) {
        final android.media.MediaPlayer mp =
                android.media.MediaPlayer.create(ctx, R.raw.chime);
        if (mp == null) return;
        mp.setOnCompletionListener(
                new android.media.MediaPlayer.OnCompletionListener() {
                    @Override
                    public void onCompletion(android.media.MediaPlayer p) {
                        try {
                            p.release();
                        } catch (Throwable ignored) {
                        }
                    }
                });
        mp.setOnErrorListener(
                new android.media.MediaPlayer.OnErrorListener() {
                    @Override
                    public boolean onError(android.media.MediaPlayer p,
                                           int what, int extra) {
                        try {
                            p.release();
                        } catch (Throwable ignored) {
                        }
                        return true;
                    }
                });
        mp.start();
    }
}
