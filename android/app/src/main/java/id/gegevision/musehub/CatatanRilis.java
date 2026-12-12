package id.gegevision.musehub;

/**
 * Catatan pembaruan APK Muse Hub — dibundel di dalam aplikasi, ditulis
 * tangan dari riwayat rilis yang benar-benar terverifikasi (sumbernya
 * HASIL-APK.md di folder proyek). Mengikuti aturan desktop R23
 * (lib/changelog.js): hanya perubahan yang berhasil dirilis yang masuk;
 * percobaan yang gagal tidak dicatat dan tidak dinarasikan — karena itu
 * v0.1 (percobaan yang digantikan sebelum lolos) sengaja tidak ada di
 * sini. Tiap entri membawa jumlah butir yang sama dalam ID dan EN.
 */
public final class CatatanRilis {

    public static final class Entri {
        public final String versi;
        public final String tanggal;
        public final String[] id;
        public final String[] en;

        Entri(String versi, String tanggal, String[] id, String[] en) {
            this.versi = versi;
            this.tanggal = tanggal;
            this.id = id;
            this.en = en;
        }

        public String[] butir() {
            return Bahasa.inggris() ? en : id;
        }
    }

    public static final Entri[] DAFTAR = {
            new Entri("1.7.1", "2026-12-13",
                    new String[]{
                            "Perbaikan: data papan yang sengaja dikosongkan sekarang dihormati seperti di desktop — papan lama tidak muncul lagi, dan Daftar Skill tetap tampil walau papannya kosong.",
                    },
                    new String[]{
                            "Fix: deliberately emptied board data is now respected like on desktop — the old board no longer reappears, and the Skill List still shows even when boards are empty.",
                    }),
            new Entri("1.7.0", "2026-12-07",
                    new String[]{
                            "Baru: Broadcast ke semua akun — satu pesan dikirim ke semua akun yang dipilih dari layar Broadcast, dengan deteksi login per slot, progres per akun, dan ringkasan hasil; kiriman yang terputus bisa dilanjutkan.",
                            "Baru: Bangunkan Semua membangunkan semua akun yang login lewat notifikasi per slot, dengan jeda 5 menit dan tombol Lanjutkan; pengawas pesan yang baru bisa dihidupkan per perangkat, membunyikan lonceng dan memberi tahu saat balasan Muse selesai — mati secara bawaan.",
                            "Baru: batas sesi hangat — slot yang lama tidak dibuka dibekukan otomatis supaya aplikasi tetap ringan, dengan registrasi yang bertahan; tombol Diagnostik baru di kartu kuota menyimpan tangkapan panel pemakaian untuk memeriksa bila angkanya janggal.",
                            "Baru: layar Log Unduhan mencatat unduhan tiap slot (sampai 200 entri terakhir), grafik batang 7 hari menunjukkan kapan akun dibuka, dan tampilan dirapikan — wallpaper gradasi, tema Sistem mengikuti perangkat, tampilan kisi atau daftar, plus foto avatar kustom per slot.",
                    },
                    new String[]{
                            "New: Broadcast to every account — send one message to all the accounts you pick from the Broadcast screen, with per-slot sign-in detection, per-account progress, and a results summary; an interrupted send can be resumed.",
                            "New: Wake All wakes every signed-in account through a notification per slot, with a 5-minute gap and a Resume button; the new message watcher can be switched on for the device, chiming and notifying when a Muse reply finishes — off by default.",
                            "New: a warm-session limit — slots left unopened for a while are frozen automatically to keep the app light, with a registry that survives restarts; a new Diagnostics button on the quota card saves a snapshot of the usage panel to check when the numbers look off.",
                            "New: a Downloads Log screen records each slot\u2019s downloads (the last 200 entries), a 7-day bar chart shows when accounts were opened, and the look is tidied up — gradient wallpapers, a System theme that follows the device, grid or list view, plus a custom avatar photo per slot.",
                    }),
            new Entri("1.6.0", "2026-12-06",
                    new String[]{
                            "Baru: Papan Kerja — papan Stok Konten dan Microstock tampil dari berkas data yang sama dengan Muse Hub desktop, lengkap dengan chip ringkasan, kelompok stok, dan tombol keputusan ACC/Revisi/Tunda; item yang ditahan terkunci seperti di desktop.",
                            "Baru: Daftar Skill — katalog skill kantor per kelompok, terbawa di berkas data yang sama.",
                            "Baru: panel Sumber Data Papan di Pengaturan — impor berkas data hub-data.json secara manual dan ekspor berkas keputusan untuk diteruskan ke PC kantor; belum ada sinkron otomatis di HP, dan itu ditulis terbuka di panelnya.",
                    },
                    new String[]{
                            "New: Work Boards — the Content Stock and Microstock boards render from the same data file as the Muse Hub desktop app, with summary chips, stock groups, and Approve/Revise/Postpone decision buttons; held items stay locked, just like on desktop.",
                            "New: Skill List — the office skill catalogue by group, carried in the same data file.",
                            "New: a Board Data Source panel in Settings — import the hub-data.json file manually and export the decisions file to pass to the office PC; there is no automatic sync on the phone yet, and the panel says so openly.",
                    }),
            new Entri("1.5.0", "2026-12-06",
                    new String[]{
                            "Baru: halaman Pengaturan — tema Terang/Gelap dengan palet gelap yang sama seperti Muse Hub desktop, bahasa Indonesia/English, panel Data & Sesi, Tentang, Sosial Media, dan Kode Sumber.",
                            "Baru: warna aksen tiap akun bisa diganti dari menu tekan-lama kartunya (8 warna palet desktop) dan tersimpan di roster.",
                            "Baru: panel Catatan Pembaruan ini, plus tombol Cek pembaruan yang menunjukkan status versi terhadap rilis GitHub Muse Hub.",
                    },
                    new String[]{
                            "New: a Settings page — Light/Dark themes with the same dark palette as the Muse Hub desktop app, Indonesian/English language, Data & Sessions, About, Social Media, and Source Code panels.",
                            "New: each account\u2019s accent colour can be changed from its card\u2019s long-press menu (the 8 desktop palette colours) and is saved in the roster.",
                            "New: this Update Log panel, plus a Check for updates button that shows version status against Muse Hub\u2019s GitHub releases.",
                    }),
            new Entri("1.4.0", "2026-12-06",
                    new String[]{
                            "Baru: Ruang Obrolan — satu ruang bersama semua akun di perangkat ini, gelembung beraksen warna akun, dan strip anggota dengan status langsung.",
                            "Baru: relay bel — sebut @nama akun untuk membunyikan bel ke jendelanya; balasan dari pita bel meneruskan relay sampai maksimal 3 ronde, persis aturan desktop.",
                    },
                    new String[]{
                            "New: Chat Room — one room shared by every account on this device, account-coloured bubbles, and a member strip with live status.",
                            "New: bell relay — mention @an account name to ring a bell into its window; replies from the bell strip carry the relay on for up to 3 rounds, the same rule as the desktop app.",
                    }),
            new Entri("1.3.0", "2026-12-06",
                    new String[]{
                            "Baru: titik status jujur di kartu akun — Sudah login, Perlu login, atau data terakhir bertanda waktu; hijau hanya keluar dari laporan segar proses akun itu sendiri.",
                            "Baru: blok Kuota Token di kartu — nama paket, bar Weekly dan Additional dengan persen terpakai dan sisa dari label server, plus cap waktu Sync dan penanda data basi.",
                    },
                    new String[]{
                            "New: an honest status dot on each account card — Logged in, Needs login, or last data with a time stamp; green only ever comes from a fresh report by the account\u2019s own process.",
                            "New: a Token Quota block on the card — plan name, Weekly and Additional bars with used percent and the remainder from the server label, plus a Sync time stamp and a stale-data marker.",
                    }),
            new Entri("1.2.0", "2026-12-06",
                    new String[]{
                            "Baru: tampilan disamakan dengan Muse Hub desktop — token warna dan komposisi Beranda yang sama, avatar piksel per akun dari kode desktop, dan ikon launcher kucing resmi.",
                            "Baru: bilah jendela akun mengikuti strip web desktop — tombol kembali, avatar akun, nama akun, dan tombol Muat ulang.",
                    },
                    new String[]{
                            "New: the look now matches the Muse Hub desktop app — the same colour tokens and Home composition, per-account pixel avatars ported from the desktop code, and the official cat launcher icon.",
                            "New: the account window bar follows the desktop web strip — back button, account avatar, account name, and a Reload button.",
                    }),
            new Entri("1.1.0", "2026-12-06",
                    new String[]{
                            "Baru: Beranda mulai kosong dan bersih — akun ditambah sendiri dari tombol Tambah Akun dan kartunya baru muncul; tekan lama kartu untuk ganti nama atau hapus akun.",
                            "Sebanyak 12 slot akun generik tersedia tanpa nama bawaan apa pun; tiap akun tetap login di proses dan profil WebView-nya sendiri.",
                    },
                    new String[]{
                            "New: Home starts empty and clean — accounts are added with the Add Account button and only then appear as cards; long-press a card to rename or delete the account.",
                            "12 generic account slots are available with no built-in names at all; each account stays signed in inside its own process and WebView profile.",
                    }),
            new Entri("1.0.0", "2026-12-06",
                    new String[]{
                            "Rilis pertama: banyak akun Muse dalam satu aplikasi Android — tiap akun jendelanya sendiri, sesi login tersimpan lokal dan terpisah per akun.",
                    },
                    new String[]{
                            "First release: many Muse accounts in one Android app — each account gets its own window, and sign-in sessions are stored locally, separate per account.",
                    }),
    };

    private CatatanRilis() {
    }
}
