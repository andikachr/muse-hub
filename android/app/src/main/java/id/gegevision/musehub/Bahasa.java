package id.gegevision.musehub;

/**
 * Kamus string UI aplikasi (Indonesia / English). Istilah mengikuti
 * kamus desktop `lib/i18n-dict.js` untuk kunci yang sama (Beranda=Home,
 * Pengaturan=Settings, Kuota token=Token quota, status, panel
 * Pengaturan, dst.); string khas Android (subnote Beranda versi HP,
 * teks bel, panel Tampilan) diterjemahkan dengan gaya yang sama.
 * Hanya string UI aplikasi — isi halaman muse.ai dan label kuota dari
 * server tidak pernah diterjemahkan (aturan yang sama dengan desktop).
 *
 * Bahasa aktif dibaca dari Preferensi (dimuat Tema.muat di tiap
 * Activity). Pola {nama}/{n}/{v}/{when} diganti pemanggil.
 */
public final class Bahasa {

    private static String kode = Preferensi.BAHASA_ID;

    private Bahasa() {
    }

    public static void atur(String kodeBaru) {
        kode = Preferensi.BAHASA_EN.equals(kodeBaru)
                ? Preferensi.BAHASA_EN : Preferensi.BAHASA_ID;
    }

    public static boolean inggris() {
        return Preferensi.BAHASA_EN.equals(kode);
    }

    private static String g(String id, String en) {
        return inggris() ? en : id;
    }

    public static String t(String kunci) {
        switch (kunci) {
            // ---- umum / dialog ----
            case "simpan": return g("Simpan", "Save");
            case "batal": return g("Batal", "Cancel");
            case "hapus": return g("Hapus", "Delete");
            case "mengerti": return g("Mengerti", "Got it");
            case "tutup": return g("Tutup", "Close");

            // ---- Beranda ----
            case "beranda": return g("Beranda", "Home");
            case "pengaturan": return g("Pengaturan", "Settings");
            case "tambahAkun": return g("+ Tambah akun", "+ Add account");
            case "subnote": return g(
                    "Satu aplikasi buat semua akun Muse kamu. Tiap akun login "
                            + "di sesinya sendiri dan tetap tersimpan di perangkat ini — "
                            + "tambah akun di bawah, lalu ketuk kartunya buat membuka sesinya.",
                    "One app for all your Muse accounts. Each account signs in "
                            + "in its own session and stays saved on this device — "
                            + "add accounts below, then tap a card to open its session.");
            case "ruangObrolan": return g("Ruang Obrolan", "Chat Room");
            case "belMenunggu": return g(
                    "{n} bel menunggu", "{n} bells waiting");
            case "pilihAkun": return g("Pilih Akun", "Choose Account");
            case "kapasitas": return g(
                    "Kapasitas {maks} akun. Tekan lama kartu akun untuk ganti "
                            + "nama, ganti warna aksen, atau hapus.",
                    "Capacity {maks} accounts. Long-press an account card to "
                            + "rename it, change its accent colour, or delete it.");
            case "kosongJudul": return g("Belum ada akun", "No accounts yet");
            case "kosongIsi": return g(
                    "Tambah akun Muse pertamamu lewat tombol + Tambah akun di "
                            + "atas — tiap akun login di sesinya sendiri dan tetap "
                            + "tersimpan di perangkat ini, terpisah satu sama lain.",
                    "Add your first Muse account with the + Add account button "
                            + "above — each account signs in in its own session and "
                            + "stays saved on this device, separate from the others.");
            case "disclaimerJudul": return g(
                    "Sebelum mulai, baca ini dulu", "Read this before you start");
            case "disclaimerIsi": return g(
                    "Muse Hub bukan aplikasi resmi Meta. Login tetap dilakukan "
                            + "di halaman Muse — aplikasi ini tidak pernah melihat atau "
                            + "menyimpan kata sandimu. Sesi tiap akun tersimpan lokal di "
                            + "perangkat ini dan terpisah satu sama lain. Memakai banyak "
                            + "akun sekaligus sepenuhnya tanggung jawab pemakai; aplikasi "
                            + "ini tidak mengakali verifikasi atau batas apa pun dari Muse.",
                    "Muse Hub is not an official Meta app. Sign-in always happens "
                            + "on the Muse page itself — this app never sees or stores "
                            + "your password. Each account session is stored locally on "
                            + "this device, separate from the others. Using many accounts "
                            + "at once is entirely the user\u2019s responsibility; this app "
                            + "does not bypass any Muse verification or limit.");

            // ---- dialog akun ----
            case "tambahJudul": return g("Tambah Akun", "Add Account");
            case "tambahPesan": return g(
                    "Nama ini hanya label di Beranda — login tetap kamu "
                            + "isi sendiri di dalam jendela akunnya.",
                    "This name is only a label on Home — you still sign in "
                            + "yourself inside the account\u2019s window.");
            case "namaPetunjuk": return g(
                    "Nama tampilan akun", "Account display name");
            case "namaKosong": return g(
                    "Nama tidak boleh kosong", "Name must not be empty");
            case "slotPenuhJudul": return g(
                    "Semua slot terpakai", "All slots in use");
            case "slotPenuhPesan": return g(
                    "Semua slot terpakai — kapasitas aplikasi ini "
                            + "{maks} akun. Hapus akun yang tidak dipakai "
                            + "dulu untuk menambah akun baru.",
                    "All slots are in use — this app\u2019s capacity is "
                            + "{maks} accounts. Delete an account you no longer "
                            + "use first to add a new one.");
            case "slotPenuhToast": return g(
                    "Semua slot terpakai", "All slots are in use");
            case "gantiNama": return g("Ganti Nama", "Rename");
            case "hapusAkun": return g("Hapus Akun", "Delete Account");
            case "gantiWarna": return g(
                    "Ganti Warna Aksen", "Change Accent Colour");
            case "hapusPesan": return g(
                    "Hapus \"{nama}\"? Akun dikeluarkan dari "
                            + "Beranda dan data sesi login di slotnya dihapus dari "
                            + "perangkat.",
                    "Delete \"{nama}\"? The account is removed from "
                            + "Home and its sign-in session data in that slot is "
                            + "deleted from this device.");
            case "akunDihapus": return g("Akun dihapus", "Account deleted");

            // ---- kuota (label server tidak diterjemahkan) ----
            case "kuotaJudul": return g("Kuota Token", "Token Quota");
            case "kuotaBelum": return g(
                    "Kuota token: belum dimuat", "Token quota: not loaded yet");
            case "kuotaBasi": return g(
                    "belum bisa disegarkan — data terakhir {when}",
                    "could not be refreshed — last data {when}");

            // ---- diagnostik probe kuota (Task 10) ----
            case "diagJudul": return g("Diagnostik kuota", "Quota diagnostics");
            case "diagLihat": return g("Lihat diagnostik", "View diagnostics");
            case "diagBelum": return g(
                    "Belum ada tangkapan probe untuk slot ini.",
                    "No probe capture for this slot yet.");
            case "diagSumber": return g("Sumber: {s}", "Source: {s}");
            case "diagWaktu": return g("Waktu: {w}", "Captured: {w}");
            case "diagSalin": return g("Salin", "Copy");
            case "diagDisalin": return g("Disalin", "Copied");

            // ---- status akun ----
            case "stSudahLogin": return g("Sudah login", "Logged in");
            case "stPerluLogin": return g("Perlu login", "Needs login");
            case "stBelumDibuka": return g("Belum dibuka", "Not opened yet");
            case "stBelumTermuat": return g(
                    "Belum termuat sesi ini", "Session not loaded yet");
            case "stMemeriksa": return g("Memeriksa sesi", "Checking session");
            case "stBelumJelas": return g(
                    "Status belum jelas", "Status unclear");
            case "stDataTerakhir": return g(
                    " · data terakhir {jam}", " · last data {jam}");

            // ---- Ruang Obrolan ----
            case "ruangSub": return g(
                    "{n} akun · satu ruang bersama di perangkat ini",
                    "{n} accounts · one shared room on this device");
            case "menulisSebagai": return g("Menulis sebagai:", "Writing as:");
            case "petunjukPesan": return g(
                    "Tulis pesan… sebut @Nama atau @semua untuk membel akun lain",
                    "Write a message\u2026 mention @Name or @all to ring another account");
            case "kirim": return g("Kirim", "Send");
            case "ruangKosong": return g(
                    "Ruang masih kosong. Tulis pesan pertama sebagai "
                            + "salah satu akun — sebut @Nama akun lain atau @semua "
                            + "untuk membunyikan bel ke jendelanya.",
                    "The room is still empty. Write the first message as "
                            + "one of the accounts — mention @another account\u2019s "
                            + "name or @all to ring a bell into its window.");
            case "lepas": return g("Lepas", "Detach");
            case "konteksBel": return g(
                    "Membalas bel dari {nama} · Ronde {n} — sebut @akun lain untuk melanjutkan relay",
                    "Replying to a bell from {nama} · Round {n} — mention @another account to continue the relay");
            case "pilRelay": return g(
                    "Relay · {dari} → {ke} · Ronde {n}",
                    "Relay · {dari} → {ke} · Round {n}");
            case "rantaiDitutup": return g(
                    "Rantai relay ditutup — batas 3 ronde tercapai.",
                    "Relay chain closed — the 3-round limit was reached.");
            case "belTerkirimCatatan": return g(
                    "Bel terkirim ke {nama} · Ronde {n}",
                    "Bell sent to {nama} · Round {n}");
            case "belDialogJudul": return g("Bel terkirim", "Bell sent");
            case "belDialogPesan": return g(
                    "Bel untuk {nama} sudah dicatat. Buka jendela {pertama} sekarang untuk membangunkannya?",
                    "The bell for {nama} is recorded. Open {pertama}\u2019s window now to wake it?");
            case "belDialogPesanManual": return g(
                    "Buka jendela {nama} sekarang untuk membangunkannya?",
                    "Open {nama}\u2019s window now to wake it?");
            case "bukaX": return g("Buka {nama}", "Open {nama}");
            case "nantiSaja": return g("Nanti saja", "Later");
            case "toastTambahDulu": return g(
                    "Tambah akun dulu di Beranda untuk menulis",
                    "Add an account on Home first to write");
            case "toastTakAdaAkunLain": return g(
                    "Tidak ada akun lain untuk dibel",
                    "No other account to ring");
            case "belManualJudul": return g(
                    "Bel pesan ini ke\u2026", "Ring this message to\u2026");

            // ---- jendela akun ----
            case "muatUlang": return g("Muat ulang", "Reload");
            case "pitaJudul": return g(
                    "Pesan dari ruang — dari {nama} · Ronde {n}",
                    "Message from the room — from {nama} · Round {n}");
            case "balasDiRuang": return g("Balas di Ruang", "Reply in Room");
            case "catatanBukaBel": return g(
                    "{akun} membuka bel dari {dari}",
                    "{akun} opened a bell from {dari}");
            case "pilihBerkas": return g("Pilih berkas", "Choose a file");

            // ---- Papan Kerja (v1.6.0; istilah dari kamus desktop) ----
            case "kembali": return g("Kembali", "Back");
            case "segarkan": return g("Segarkan", "Refresh");
            case "papanKerja": return g("PAPAN KERJA", "WORK BOARDS");
            case "papanKerjaPolos": return g("Papan Kerja", "Work Boards");
            case "stokKonten": return g("Stok Konten", "Content Stock");
            case "daftarSkill": return g("Daftar Skill", "Skill List");
            case "waktuHariIni": return g("hari ini", "today");
            case "waktuBesok": return g("besok", "tomorrow");
            case "papanDiperbarui": return g(
                    "diperbarui {when}", "updated {when}");
            case "papanButuh": return g(
                    "butuh keputusanmu", "needs your call");
            case "papanTercatat": return g(
                    "Tercatat — menunggu sinkron", "Recorded — waiting for sync");
            case "keputusanGagal": return g(
                    "Keputusan tidak bisa dicatat untuk item ini",
                    "This decision could not be recorded for this item");
            case "papanBelumJudul": return g(
                    "Data papan belum sampai ke perangkat ini",
                    "Board data has not reached this device yet");
            case "papanBelumIsi": return g(
                    "Papan membaca berkas data hub-data.json yang diimpor ke perangkat ini. Di kantor, berkas itu diisi kiriman sinkron dari server ke PC Muse Hub — di HP belum ada jalur sinkron otomatis, jadi berkasnya diimpor manual lewat Pengaturan → Sumber Data Papan. Begitu berkas pertama masuk, isinya muncul di sini.",
                    "Boards read a hub-data.json file imported onto this device. At the office that file is filled by sync deliveries from the server to the Muse Hub PC — on a phone there is no automatic sync path yet, so the file is imported manually via Settings → Board Data Source. Once the first file lands, its contents show up here.");
            case "keSumberPapan": return g(
                    "Buka Sumber Data Papan", "Open Board Data Source");
            case "saluranKosong": return g("belum ada stok", "no stock yet");

            // ---- Daftar Skill ----
            case "skillSub": return g(
                    "Kemampuan yang terpasang di kantor — kelihatan siapa bisa apa",
                    "What is installed at the office — see who can do what");
            case "skillTotalTeks": return g(
                    "skill terpasang, kebagi {groups} kelompok",
                    "skills installed, split into {groups} groups");
            case "skillAturan": return g(
                    "Aturan kantor: skill custom didahulukan dari skill bawaan untuk domain yang sama",
                    "Office rule: custom skills come first over built-in skills for the same domain");
            case "skillJumlah": return g("{n} skill", "{n} skills");
            case "skillLagi": return g("+{n} lagi", "+{n} more");
            case "skillBelumJudul": return g(
                    "Daftar skill belum sampai ke perangkat ini",
                    "The skill list has not reached this device yet");
            case "skillKaki": return g(
                    "Daftar ini dibaca dari katalog skill kantor yang terpasang, yang ikut terbawa di dalam berkas data papan. Skill baru yang dipasang lewat jalur kantor muncul di sini sesudah berkas data disegarkan — nggak perlu daftar ulang manual.",
                    "This list is read from the office\u2019s installed skill catalogue, carried inside the board data file. A skill installed through the office path shows up here after the data file is refreshed — no manual re-listing needed.");

            // ---- Sumber Data Papan (panel Pengaturan) ----
            case "sumberPapanJudul": return g(
                    "Sumber Data Papan", "Board Data Source");
            case "sumberPapanIsi": return g(
                    "Panel Papan Kerja membaca satu berkas data JSON (hub-data.json) di perangkat ini. Di kantor berkas itu diisi kiriman sinkron dari server ke PC — di HP belum ada jalur sinkron otomatis, jadi berkas diimpor manual lewat tombol di bawah dan diganti dengan impor ulang. Isinya memuat judul konten yang belum tayang dan antrean Pinkle: simpan berkasnya untuk kantor, jangan dibagikan ke tempat publik.",
                    "The Work Boards panels read one JSON data file (hub-data.json) on this device. At the office that file is filled by sync deliveries from the server to the PC — on a phone there is no automatic sync path yet, so the file is imported manually with the button below and replaced by importing again. Its contents include unreleased content titles and the Pinkle queue: keep the file inside the office, never share it anywhere public.");
            case "sumberPapanAda": return g(
                    "Berkas aktif: hub-data.json — {when} · {papan} papan · {menunggu} item menunggu keputusan",
                    "Active file: hub-data.json — {when} · {papan} boards · {menunggu} items awaiting a decision");
            case "sumberPapanAdaTanpaWaktu": return g(
                    "Berkas aktif: hub-data.json · {papan} papan · {menunggu} item menunggu keputusan",
                    "Active file: hub-data.json · {papan} boards · {menunggu} items awaiting a decision");
            case "sumberPapanKosong": return g(
                    "Belum ada berkas data papan di perangkat ini.",
                    "No board data file on this device yet.");
            case "imporBerkas": return g("Impor berkas\u2026", "Import file\u2026");
            case "eksporKeputusan": return g(
                    "Ekspor keputusan", "Export decisions");
            case "keputusanTercatatN": return g(
                    "{n} keputusan tercatat di berkas keluar (hub-decisions-out.jsonl). Ekspor berkasnya dan teruskan ke PC kantor supaya keputusanmu diterapkan pada sinkron berikutnya.",
                    "{n} decisions recorded in the outbox file (hub-decisions-out.jsonl). Export the file and pass it to the office PC so your decisions are applied at the next sync.");
            case "keputusanKosong": return g(
                    "Belum ada keputusan tercatat dari papan di perangkat ini.",
                    "No decisions recorded from the boards on this device yet.");
            case "imporBerhasil": return g(
                    "Berkas data papan masuk — {papan} papan, {item} item.",
                    "Board data file imported — {papan} boards, {item} items.");
            case "imporGagal": return g(
                    "Berkas itu tidak bisa dibaca sebagai data papan Muse Hub.",
                    "That file could not be read as Muse Hub board data.");
            case "judulEkspor": return g(
                    "Kirim berkas keputusan", "Send the decisions file");

            // ---- Pengaturan ----
            case "pengaturanSub": return g(
                    "Cek pembaruan, baca catatan perubahannya, dan atur hal-hal lain soal Muse Hub di halaman ini.",
                    "Check for updates, read the update log, and manage the rest of Muse Hub from this page.");
            case "updJudul": return g("Pembaruan", "Updates");
            case "updTerpasang": return g(
                    "Versi terpasang: {v}", "Installed version: {v}");
            case "updIsi": return g(
                    "Tombol di bawah memeriksa halaman rilis Muse Hub di GitHub. Kalau ada versi yang lebih baru dari yang terpasang, kamu unduh dan pasang sendiri dari sana. Muse Hub tidak memasang pembaruan otomatis.",
                    "The button below checks Muse Hub\u2019s release page on GitHub. If a newer version than the one installed is out, you download and install it yourself from there. Muse Hub never installs updates on its own.");
            case "updCatatanDesktop": return g(
                    "Catatan: rilis di GitHub berisi paket Muse Hub untuk desktop. Versi Android dibagikan terpisah sebagai berkas APK — panel ini hanya menunjukkan status versi dan tidak mengunduh apa pun.",
                    "Note: GitHub releases carry the Muse Hub desktop packages. The Android version is shared separately as an APK file — this panel only shows version status and downloads nothing.");
            case "cekPembaruan": return g("Cek pembaruan", "Check for updates");
            case "sedangMemeriksa": return g("Sedang memeriksa\u2026", "Checking\u2026");
            case "adaBaru": return g(
                    "Ada versi baru: v{v}.", "A new version is available: v{v}.");
            case "sudahTerbaru": return g(
                    "Sudah versi terbaru (v{v}).", "You are on the latest version (v{v}).");
            case "cekGagal": return g(
                    "Pemeriksaan pembaruan belum berhasil. Periksa koneksi internetmu, lalu coba lagi.",
                    "The update check did not go through. Check your internet connection, then try again.");
            case "bukaRilis": return g(
                    "Buka halaman rilis", "Open the release page");
            case "semuaRilis": return g(
                    "Lihat semua rilis", "See all releases");
            case "lihatCatatan": return g(
                    "Lihat catatan pembaruan", "See the update log");
            case "tampilan": return g("Tampilan", "Appearance");
            case "modeGelap": return g("Mode gelap", "Dark mode");
            case "terang": return g("Terang", "Light");
            case "gelap": return g("Gelap", "Dark");
            case "temaIsi": return g(
                    "Tema tampilan aplikasi. Mode gelap memakai palet gelap yang sama dengan Muse Hub desktop. Pilihan langsung berlaku ke semua layar, termasuk jendela akun, dan tersimpan.",
                    "The app\u2019s display theme. Dark mode uses the same dark palette as the Muse Hub desktop app. Your choice applies right away to every screen, including account windows, and is saved.");
            case "bahasaJudul": return g("Bahasa", "Language");
            case "bahasaIsi": return g(
                    "Bahasa tampilan aplikasi. Begitu dipilih, bahasa langsung berganti dan pilihanmu tersimpan. Tidak perlu mulai ulang.",
                    "The app\u2019s display language. It changes as soon as you pick one, and your choice is saved. No restart needed.");
            case "catatanJudul": return g("Catatan Pembaruan", "Update Log");
            case "catatanIsi": return g(
                    "Catatan perubahan Muse Hub dari versi ke versi. Di sini hanya dicatat perubahan yang berhasil dirilis. Versi yang terpasang di perangkat ini ditandai \u201CVersi kamu\u201D.",
                    "Muse Hub\u2019s changes in each version. Only changes that shipped successfully are listed here. The version installed on this device is marked \u201CYour version\u201D.");
            case "versiKamu": return g("Versi kamu", "Your version");
            case "dataJudul": return g("Data & Sesi", "Data & Sessions");
            case "dataIsi1": return g(
                    "Semua data Muse Hub tersimpan lokal di perangkat ini, di folder data aplikasi. Isinya daftar akun, sesi login tiap akun, cache kuota token, dan preferensi tampilan.",
                    "All Muse Hub data is stored locally on this device, in the app\u2019s data folder. It holds the account list, each account\u2019s sign-in session, the token quota cache, and display preferences.");
            case "dataIsi2": return g(
                    "Sesi tiap akun terpisah, jadi satu akun tidak bisa membaca sesi akun lain. Login selalu terjadi di halaman Muse langsung. Muse Hub tidak pernah melihat, meminta, atau menyimpan kata sandimu.",
                    "Each account\u2019s session is separate, so one account cannot read another\u2019s session. Sign-in always happens on the Muse page itself. Muse Hub never sees, asks for, or stores your password.");
            case "tentangVersi": return g("Versi {v}", "Version {v}");
            case "devBy": return g(
                    "Dikembangkan oleh Pican Dev — Gege Vision",
                    "Developed by Pican Dev — Gege Vision");
            case "devAbout": return g(
                    "Muse Hub menampung banyak akun Muse dalam satu aplikasi. Tiap akun masuk dengan sesinya sendiri, tersimpan lokal di perangkat ini dan terpisah dari akun lain, jadi berpindah akun tidak perlu keluar-masuk berulang kali.",
                    "Muse Hub holds many Muse accounts in one app. Each account signs in with its own session, stored locally on this device and kept separate from the others, so switching accounts does not mean signing in and out over and over.");
            case "devPrivate": return g(
                    "Aplikasi pribadi, bukan produk resmi Meta.",
                    "A personal app, not an official Meta product.");
            case "sosialJudul": return g("Sosial Media", "Social Media");
            case "sosialIsi": return g(
                    "Pengembang Muse Hub bisa diikuti lewat akun-akun di bawah ini. Kabar versi baru dan cerita di balik pembuatannya biasanya dibagikan di sana. Masukan atau laporan bug juga boleh disampaikan lewat sini.",
                    "The Muse Hub developer can be followed through the accounts below. News of new versions and the story behind them is usually shared there. Feedback or bug reports are welcome there too.");
            case "sumberJudul": return g("Kode Sumber", "Source Code");
            case "sumberIsi": return g(
                    "Kode sumber Muse Hub terbuka di GitHub dan bisa dibaca siapa saja. Unduhan versi terbaru dan catatan perubahan tiap rilis diterbitkan di sana.",
                    "Muse Hub\u2019s source code is open on GitHub for anyone to read. Downloads of the newest version and each release\u2019s change notes are published there.");
            case "sumberGithub": return g("GitHub", "GitHub");
            case "rilisUnduhan": return g(
                    "Rilis & unduhan", "Releases & downloads");

            // ---- Broadcast (Task 4 ATM Musenatix) ----
            case "broadcast": return g("Broadcast", "Broadcast");
            case "broadcastSub": return g(
                    "Kirim satu pesan sebagai chat baru ke beberapa akun sekaligus, "
                            + "satu demi satu. Akun yang belum login dilaporkan gagal "
                            + "dengan alasan login — tidak pernah dilaporkan terkirim.",
                    "Send one message as a new chat to several accounts at once, "
                            + "one after another. An account that is not signed in is "
                            + "reported as failed with reason login — never as sent.");
            case "broadcastHint": return g(
                    "Tulis pesan Broadcast…", "Write the Broadcast message…");
            case "broadcastPilihAkun": return g("Pilih Akun", "Choose Accounts");
            case "broadcastPilihSemua": return g("Pilih semua", "Select all");
            case "broadcastKirim": return g("Kirim", "Send");
            case "broadcastProgres": return g(
                    "Progres: {a}/{b} selesai", "Progress: {a}/{b} done");
            case "broadcastRingkasan": return g(
                    "Selesai — total {total} · terkirim {ok} · gagal {gagal}",
                    "Done — total {total} · sent {ok} · failed {gagal}");
            case "broadcastTerkirim": return g("Terkirim", "Sent");
            case "broadcastGagal": return g("Gagal", "Failed");
            case "broadcastMenunggu": return g("Menunggu", "Waiting");
            case "broadcastMengirim": return g("Mengirim…", "Sending…");
            case "broadcastDibatalkan": return g("Dibatalkan", "Cancelled");
            case "broadcastLanjutkan": return g(
                    "Lanjutkan job yang belum selesai",
                    "Resume the unfinished job");
            case "broadcastTidakAdaAkun": return g(
                    "Belum ada akun — tambah akun dulu di Beranda.",
                    "No accounts yet — add an account on Home first.");
            case "broadcastTanpaIzin": return g(
                    "Izin notifikasi ditolak — Broadcast tetap jalan, tapi tanpa "
                            + "notifikasi progres. Nyalakan izin notifikasi aplikasi ini "
                            + "di Pengaturan perangkat bila menginginkannya.",
                    "Notification permission was denied — Broadcast still runs, "
                            + "but without a progress notification. Turn the app\u2019s "
                            + "notification permission on in device Settings if you want it.");

            // ---- Bangunkan Semua (Task 6 ATM Musenatix) ----
            // Isi notifikasi verbatim brief: "Pesan baru di salah satu
            // akun Muse" (netral, tanpa isi pesan). Kunci lain cermin
            // desktop Task 5 (wakeAllBtn / wakeAllDone / wakeAllNone /
            // wakeAllCooldownMsg); isi desktop ("Ada pesan baru di Muse
            // Talk…") TIDAK dipakai — brief Android menetapkan isinya.
            case "bangunkanSemua": return g("Bangunkan Semua", "Wake All");
            case "bangunkanIsi": return g(
                    "Pesan baru di salah satu akun Muse",
                    "Something new is waiting on one of your Muse accounts");
            case "bangunkanSelesai": return g(
                    "Membangunkan {n} akun.", "Waking {n} accounts.");
            case "bangunkanTidakAda": return g(
                    "Tidak ada akun login yang bisa dibangunkan.",
                    "No logged-in account to wake.");
            case "bangunkanCooldown": return g(
                    "Tunggu {sisa} lagi sebelum membangunkan semua akun.",
                    "Wait {sisa} before waking all accounts again.");
            case "bangunkanIzinDitolak": return g(
                    "Izin notifikasi ditolak — tidak ada notifikasi "
                            + "bangunkan yang dikirim. Nyalakan izin "
                            + "notifikasi aplikasi ini di Pengaturan "
                            + "perangkat bila menginginkannya.",
                    "Notification permission was denied — no wake "
                            + "notification was sent. Turn the app\u2019s "
                            + "notification permission on in device Settings "
                            + "if you want it.");

            // ---- Sesi & Memori (Task 8 ATM Musenatix) ----
            // Teks ID verbatim brief: judul, teks jujur, label warm,
            // dan teks 0 warm. Durasi warm dihitung nyata dari warmedAt
            // (Hangat.formatDurasi), bukan angka karangan.
            case "sesiJudul": return g("Sesi & Memori", "Sessions & Memory");
            case "sesiJujur": return g(
                    "Menutup tab RAM melepaskan memori WebView tanpa "
                            + "menghapus cookie login akun.",
                    "Closing a RAM tab frees WebView memory without "
                            + "deleting the account\u2019s login cookies.");
            case "sesiWarm": return g(
                    "Warm di RAM \u2022 {durasi}", "Warm in RAM \u2022 {durasi}");
            case "sesiNol": return g("0 WebView terbuka", "0 WebViews open");

            // ---- nama warna palet (desktop color_*) ----
            case "warna_blue": return g("Biru", "Blue");
            case "warna_purple": return g("Ungu", "Purple");
            case "warna_green": return g("Hijau", "Green");
            case "warna_orange": return g("Oranye", "Orange");
            case "warna_pink": return g("Pink", "Pink");
            case "warna_teal": return g("Toska", "Teal");
            case "warna_red": return g("Merah", "Red");
            case "warna_gold": return g("Emas", "Gold");

            default: return kunci;
        }
    }
}
