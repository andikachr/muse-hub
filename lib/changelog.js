// Curated update log for Muse Hub (v1.8.2). Single source of truth for
// the "Catatan Pembaruan / Update Log" panel in Settings: the main
// process require()s this file and the shell page loads it with a
// classic <script> tag (window.MUSE_CHANGELOG). This is hand-written
// release history — never scraped at runtime. Every entry carries the
// same number of bullets in Indonesian (id) and English (en); bug
// fixes start with "Perbaikan:" / "Fix:". Content rule (Owner,
// v1.5.8): the log lists ONLY changes that shipped successfully —
// failed or insufficient attempts get no entry and are not narrated,
// so a version number may be skipped here on purpose. Sorted newest
// first — the test suite enforces all of this.
(function (root, factory) {
  const data = factory();
  if (typeof module !== 'undefined' && module.exports) module.exports = data;
  root.MUSE_CHANGELOG = data;
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';
  const ENTRIES = [
    {
      version: '1.8.2',
      date: '2026-12-13',
      id: [
        'Perbaikan: kuota token segar lagi sesudah muse.ai berganti cara memuat halamannya — aplikasi menemukan ulang jalur kuotanya sendiri, dan bila perlu membaca panel pemakaian langsung dari halaman langganan.',
      ],
      en: [
        'Fix: token quota is fresh again after muse.ai changed how its pages load — the app rediscovers the quota path on its own, and reads the usage panel straight from the subscriptions page when needed.',
      ],
    },
    {
      version: '1.8.1',
      date: '2026-12-08',
      id: [
        'Perbaikan: data papan yang sengaja dikosongkan sekarang dihormati — bila pengirim data menghapus semua papan, seksi PAPAN KERJA hilang dari sidebar, tidak lagi muncul papan kosong cadangan.',
      ],
      en: [
        'Fix: deliberately emptied board data is now respected — when the data sender removes every board, the WORK BOARDS section leaves the sidebar instead of a placeholder empty board appearing.',
      ],
    },
    {
      version: '1.8.0',
      date: '2026-12-07',
      id: [
        'Baru: Broadcast ke semua akun — satu pesan dikirim ke semua akun yang kamu pilih sekaligus dari dialog Broadcast, lengkap dengan hasil per akun dan riwayat kiriman yang tersimpan.',
        'Baru: Bangunkan Semua membangunkan semua akun yang login sekaligus lewat notifikasi Windows, dengan jeda 5 menit antar panggilan, dan akun yang dibisukan dilewati. Saklar Pantau di tiap kartu menentukan apakah balasan akun itu diawasi — akun yang tidak dipantau tidak memunculkan notifikasi balasan selesai.',
        'Baru: batas tampilan hangat — sesi akun yang lama tidak dibuka ditutup otomatis tanpa menghapus data loginnya, supaya aplikasi tetap ringan. Bila kuota server tidak terbaca, aplikasi membaca panel pemakaian dari halaman langganan dan menandainya "Cadangan · DOM".',
        'Baru: panel Log Unduhan mencatat unduhan tiap akun (sampai 200 entri terakhir), statistik balasan dilengkapi grafik batang 7 hari, dan tampilan dirapikan — wallpaper gradasi atau gambarmu sendiri, tampilan kisi atau daftar, plus foto avatar kustom per akun.',
      ],
      en: [
        'New: Broadcast to every account — send one message to all the accounts you pick at once from the Broadcast dialog, with per-account results and a saved send history.',
        'New: Wake All wakes every signed-in account at once through Windows notifications, with a 5-minute gap between calls, and muted accounts are skipped. A Watch switch on each card decides whether that account\u2019s replies are watched — unwatched accounts never raise a reply-finished notification.',
        'New: a warm-view limit — account sessions left unopened for a while are closed automatically without deleting their sign-in data, to keep the app light. When the server quota cannot be read, the app reads the usage panel from the subscriptions page and marks it "Backup · DOM".',
        'New: a Downloads Log panel records each account\u2019s downloads (the last 200 entries), reply statistics now include a 7-day bar chart, and the look is tidied up — gradient wallpapers or your own picture, grid or list view, plus a custom avatar photo per account.',
      ],
    },
    {
      version: '1.7.0',
      date: '2026-12-05',
      id: [
        'Baru: panel papan sekarang generik. Stok Konten dan Microstock tampil sebagai dua papan di bawah judul PAPAN KERJA di sidebar, lengkap dengan lencana jumlah yang menunggu keputusan. Papan berikutnya tinggal ditambah dari data, tanpa ubah aplikasi. Beranda ikut dirapikan: daftar akun yang panjang diganti kisi kartu ringkas, jadi semua akun kelihatan dalam satu layar tanpa scroll panjang.',
        'Baru: papan Microstock membaca antrean Pinkle Vault yang sama dengan Gudang Vektor — angka lulus QC, antrean trace, yang belum digenerate, kelompok per keyword, dan rencana upload per tanggal. Keputusan di papan ini tercatat di PC ini; belum ada jalur yang menerapkannya ke antrean Pinkle.',
        'Baru: label divisi dan warna aksen tiap akun bisa diubah dari Pengaturan, langsung berlaku di sidebar dan Ruang Obrolan. Lokasi berkas data papan juga bisa diganti dari Pengaturan.',
        'Perbaikan bug dan penyesuaian kecil: item terkunci di papan menolak semua keputusan; urutan panel Pengaturan dirapikan.',
      ],
      en: [
        'New: the board panels are generic now. Content Stock and Microstock show as two boards under the WORK BOARDS heading in the sidebar, each with a badge counting what waits on a decision. The next board is added from data alone, with no app change. Home got tidier too: the long account list is now a compact card grid, so every account fits on one screen without a long scroll.',
        'New: the Microstock board reads the same Pinkle Vault queue as Gudang Vektor — passed-QC counts, the trace queue, what is not generated yet, groups by keyword, and the upload plan by date. Decisions on this board are recorded on this PC; nothing applies them to the Pinkle queue yet.',
        'New: each account\u2019s division label and accent colour can be changed in Settings and apply right away in the sidebar and the Chat Room. The board data file location can be changed in Settings too.',
        'Bug fixes and small adjustments: locked board items refuse every decision; the Settings panel order was tidied up.',
      ],
    },
    {
      version: '1.6.4',
      date: '2026-12-05',
      id: [
        'Baru: panel Stok Konten menampilkan isi Bank Konten kantor di dalam Muse Hub — angka stok, kartu yang menunggu keputusanmu dengan tombol ACC, Revisi, dan Tunda, lalu stok tiap channel beserta slot tayangnya.',
        'Baru: video bertanda ditahan (stok busur) tidak bisa di-ACC dari panel ini. Tombolnya nonaktif supaya tidak ada yang tayang mendahului urutan busurnya.',
        'Baru: panel Daftar Skill merangkum skill yang terpasang di kantor ke dalam lima kelompok, jadi kelihatan siapa bisa apa.',
        'Data kedua panel dikirim dari server kantor dan cap waktu kiriman terakhirnya tampil di kepala panel. Keputusan yang kamu catat di kartu diterapkan ke Bank Konten pada sinkron berikutnya.',
      ],
      en: [
        'New: the Content Stock panel shows the office Content Bank inside Muse Hub — stock counts, cards waiting on your call with Approve, Revise, and Postpone buttons, then each channel\u2019s stock with its air slots.',
        'New: a video flagged as held (arc stock) cannot be approved from this panel. Its button stays disabled so nothing airs ahead of its arc\u2019s order.',
        'New: the Skill List panel sums up the skills installed at the office into five groups, so it is easy to see who can do what.',
        'Both panels\u2019 data is sent from the office server, and the latest delivery time shows in the panel header. A decision you record on a card is applied to the Content Bank at the next sync.',
      ],
    },
    {
      version: '1.6.3',
      date: '2026-12-05',
      id: [
        'Baru: pesan Ruang Obrolan kini masuk ke satu percakapan khusus ruang di sesi tiap akun, terpisah dari chat kerja akun itu. Chat kerja tidak lagi kecampur urusan ruang.',
        'Baru: membersihkan riwayat ruang juga mengosongkan penanda percakapan khusus itu, jadi kiriman berikutnya membuka percakapan ruang yang segar di tiap akun.',
        'Baru: gelembung balasan memakai warna khas tiap akun plus label divisinya, arah relay tampil sebagai pil di kepala gelembung, dan strip anggota di bawah header ruang menunjukkan status tiap akun.',
        'Baru: cari pesan langsung di dalam ruang, ekspor riwayat ruang ke berkas Markdown, dan label divisi tiap akun tampil di bawah namanya di sidebar.',
      ],
      en: [
        'New: Chat Room messages now land in one dedicated room conversation inside each account\u2019s session, separate from that account\u2019s working chats, so the two stay apart.',
        'New: clearing the room history also clears the dedicated-conversation markers, so the next send opens a fresh room conversation in every account.',
        'New: reply bubbles carry each account\u2019s own accent colour and division label, relay direction shows as a pill in the bubble header, and a member strip under the room header shows every account\u2019s live status.',
        'New: search messages right inside the room, export the room history to a Markdown file, and every account\u2019s division label now sits under its name in the sidebar.',
      ],
    },
    {
      version: '1.6.2',
      date: '2026-12-05',
      id: [
        'Baru: mengirim pesan dari Ruang Obrolan tidak lagi melompat ke tampilan sesi tiap akun. Pandangan ruang tetap di layar selama pesan dikirim dan balasan ditangkap.',
        'Baru: scrollbar tidak ditampilkan lagi di seluruh aplikasi. Menggulir tetap bisa dengan roda mouse, trackpad, dan keyboard.',
        'Teks-teks di halaman Pengaturan ditulis ulang supaya lebih jelas dan langsung ke maksudnya.',
      ],
      en: [
        'New: sending a message from the Chat Room no longer jumps to each account\u2019s session view. The room stays on screen while messages are sent and replies are captured.',
        'New: scrollbars are no longer shown anywhere in the app. Scrolling still works with the mouse wheel, trackpad, and keyboard.',
        'The texts on the Settings page were rewritten to read more clearly and get to the point.',
      ],
    },
    {
      version: '1.6.1',
      date: '2026-12-05',
      id: [
        'Baru: Ruang Obrolan sekarang tampil seperti grup chat beneran — pesanmu rata kanan sebagai gelembung, balasan akun rata kiri dengan avatar dan nama, header grup berisi nama ruang dan jumlah anggota, dan komposer bulat di bawah.',
        'Baru: agen bisa saling menyambung obrolan lewat relay — bila balasan sebuah akun menyebut @akun lain, pesan itu diteruskan ke akun tersebut dan balasannya masuk ke timeline yang sama, sampai maksimal 3 ronde relay per rantai.',
        'Baru: routing pesan sepenuhnya dari teks — tanpa @nama pesan terkirim ke semua akun seperti posting di grup, dan mengetik @ di komposer memunculkan daftar nama akun yang bisa dipilih.',
        'Baru: penanda \u201Csedang menjawab\u201D ala chat, progres pengiriman dengan tombol batal, lencana belum-dibaca di menu Ruang Obrolan, tombol Bersihkan riwayat, dan tangkapan balasan yang diverifikasi stabil dulu sebelum tampil di timeline.',
      ],
      en: [
        'New: the Chat Room now looks like a real group chat — your messages sit on the right as bubbles, account replies on the left with avatar and name, a group header with the room name and member count, and a rounded composer at the bottom.',
        'New: accounts can keep a conversation going through relay — when one account\u2019s reply mentions @another account, that message is forwarded to it and its reply lands in the same timeline, up to a maximum of 3 relay rounds per chain.',
        'New: message routing comes entirely from the text — with no @name a message goes to every account like a group post, and typing @ in the composer brings up a pickable list of account names.',
        'New: a chat-style typing indicator, send progress with a cancel button, an unread badge on the Chat Room menu, a Clear history button, and reply captures that are verified stable before they appear in the timeline.',
      ],
    },
    {
      version: '1.6.0',
      date: '2026-12-04',
      id: [
        'Baru: Ruang Obrolan — satu ruang bersama untuk semua akun Muse kamu. Satu pesan bisa dikirim sebagai broadcast ke semua akun, atau diarahkan ke akun tertentu dengan memilih namanya atau menulis @nama di dalam pesan.',
        'Balasan tiap akun kembali masuk ke timeline ruang yang sama, lengkap dengan nama dan avatar akun yang menjawab — obrolan semua akun terbaca di satu tempat.',
        'Riwayat ruang tersimpan lokal di PC ini dan tetap ada sesudah aplikasi dimulai ulang.',
      ],
      en: [
        'New: Chat Room — one shared room for all your Muse accounts. Send one message as a broadcast to every account, or direct it to specific accounts by picking their names or writing @name in the message.',
        'Each account\u2019s reply comes back into the same room timeline, with the answering account\u2019s name and avatar — every account\u2019s conversation reads in one place.',
        'Room history is stored locally on this PC and is still there after the app restarts.',
      ],
    },
    {
      version: '1.5.11',
      date: '2026-12-04',
      id: [
        'Baru: logo kucing Muse Hub sekarang tampil di dalam aplikasi juga — di bagian atas sidebar dan di panel Tentang pada Pengaturan, menggantikan tanda petir yang lama.',
      ],
      en: [
        'New: the Muse Hub cat logo now appears inside the app as well — at the top of the sidebar and in the About panel in Settings, replacing the old lightning mark.',
      ],
    },
    {
      version: '1.5.10',
      date: '2026-12-04',
      id: [
        'Baru: Muse Hub punya ikon aplikasinya sendiri — kucing putih melingkar di atas ubin biru, tampil di berkas aplikasi, jendela, taskbar, dan pintasan.',
      ],
      en: [
        'New: Muse Hub has its own app icon — a white curled-up cat on a blue tile, shown on the app file, window, taskbar, and shortcuts.',
      ],
    },
    {
      version: '1.5.9',
      date: '2026-12-04',
      id: [
        'Baru: bar kuota token kecil sekarang tampil di bawah nama tiap akun di sidebar — pemakaian mingguan kelihatan sekilas tanpa membuka Beranda, dan barnya berubah oranye saat kuota menipis.',
      ],
      en: [
        'New: a small token quota bar now sits under each account name in the sidebar — weekly usage is visible at a glance without opening Home, and the bar turns orange when the quota runs low.',
      ],
    },
    {
      version: '1.5.8',
      date: '2026-12-04',
      id: [
        'Panel Catatan Pembaruan kini hanya menampilkan perubahan yang berhasil dirilis — riwayat versinya lebih ringkas dan fokus pada yang benar-benar bisa kamu pakai.',
      ],
      en: [
        'The Update Log panel now shows only changes that were released successfully — the version history stays concise and focused on what you can actually use.',
      ],
    },
    {
      version: '1.5.7',
      date: '2026-12-04',
      id: [
        'Baru: panel Catatan Pembaruan ini — riwayat versi dan perubahan Muse Hub sekarang bisa dibaca langsung dari Pengaturan, dalam Bahasa Indonesia atau English.',
        'Panel ini ditautkan dari bagian Pembaruan, jadi riwayat rilis selalu seklik dari tombol Cek pembaruan.',
      ],
      en: [
        'New: this Update Log panel — Muse Hub\u2019s version history and changes can now be read right from Settings, in Indonesian or English.',
        'The panel is linked from the Updates section, so the release history is always one click from the Check for updates button.',
      ],
    },
    {
      version: '1.5.6',
      date: '2026-12-04',
      id: [
        'Chip kuota token sekarang tampil ramping di kepala tab obrolan, dan kuota akun otomatis disegarkan setiap sesinya dibuka.',
        'Peringatan kuota menipis: bila pemakaian mingguan mencapai 80% atau lebih, muncul notifikasi Windows dan penanda oranye pada akun itu — lengkap dengan tanggal resetnya.',
        'Pengaturan Bahasa baru: antarmuka aplikasi bisa diganti antara Bahasa Indonesia dan English, langsung terpakai tanpa mulai ulang.',
        'Perbaikan: label daftar akun di sidebar yang masih bertuliskan \u201CAKUN CLAUDE\u201D kini menjadi \u201CAKUN MUSE\u201D, dan copywriting panel Sosial Media & Kode Sumber ditulis ulang.',
      ],
      en: [
        'A slim token quota chip now sits in the chat tab header, and an account\u2019s quota refreshes automatically whenever its session is opened.',
        'Low-quota warning: when weekly usage reaches 80% or more, a Windows notification and an orange marker appear on that account — including its reset date.',
        'New Language setting: the app interface switches between Indonesian and English, applied instantly with no restart.',
        'Fix: the sidebar account list header that still read \u201CAKUN CLAUDE\u201D now reads \u201CAKUN MUSE\u201D, and the Social Media & Source Code panels were rewritten.',
      ],
    },
    {
      version: '1.5.5',
      date: '2026-12-04',
      id: [
        'Pemeriksaan pembaruan resmi aktif: tombol Cek pembaruan dan tombol GitHub di Pengaturan kini menunjuk ke repo Muse Hub yang sebenarnya.',
        'Kode sumber Muse Hub diterbitkan terbuka di GitHub — versi terbaru buat diunduh dan catatan tiap rilis ada di halaman rilisnya.',
      ],
      en: [
        'Update checks are officially live: the Check for updates button and the GitHub button in Settings now point at the real Muse Hub repository.',
        'Muse Hub\u2019s source code is published openly on GitHub — the latest download and each release\u2019s notes live on its releases page.',
      ],
    },
    {
      version: '1.5.4',
      date: '2026-12-03',
      id: [
        'Kuota token tiap akun kini tampil di Beranda dan panel info: paket langganan, pemakaian mingguan, dan sisa token tambahan — ada tombol Segarkan kuota juga.',
        'Nama aplikasi berubah dari Muse Multi menjadi Muse Hub. Akun, sesi login, dan datamu tidak berubah sama sekali.',
        'Halaman Pengaturan baru: keterangan pengembang, akun sosial pengembang, dan kode sumber.',
        'Perbaikan: penyegaran kuota kini berjalan andal sejak pemasangan pertama — permintaan ke server Muse sekarang membawa header keamanan yang lengkap, jadi cache kuota terisi dengan benar.',
      ],
      en: [
        'Each account\u2019s token quota now shows on the Home page and in the info panel: subscription plan, weekly usage, and remaining extra tokens — with a Refresh quota button too.',
        'The app is renamed from Muse Multi to Muse Hub. Your accounts, login sessions, and data are completely unchanged.',
        'A new Settings page: developer info, the developer\u2019s social accounts, and source code.',
        'Fix: quota refresh now runs reliably from the very first install — requests to the Muse server carry the complete security headers, so the quota cache fills in correctly.',
      ],
    },
    {
      version: '1.5.3',
      date: '2026-12-03',
      id: [
        'Perbaikan: notifikasi balasan selesai dibangun ulang dari nol mengikuti sinyal asli halaman Muse — balasan yang selesai sekarang tercatat dan diberitahukan walau kamu sedang di Beranda, tanpa harus membuka tab akun itu dulu.',
        'Notifikasi Windows kini membawa identitas resmi aplikasi (nama + pintasan Start Menu), jadi toast tampil dengan nama aplikasi yang benar.',
      ],
      en: [
        'Fix: reply-finished notifications were rebuilt from scratch around the real Muse page signals — a finished reply is now recorded and notified even while you are on the Home page, without opening that account\u2019s tab first.',
        'Windows notifications now carry the app\u2019s official identity (name + Start Menu shortcut), so toasts appear under the correct app name.',
      ],
    },
    {
      version: '1.5.2',
      date: '2026-12-03',
      id: [
        'Avatar akun bergaya piksel ala judul game retro, digambar otomatis dari inisial namamu — tampil di sidebar, Beranda, kepala sesi, dan panel info.',
        'Akun yang memakai foto kustom tidak berubah: fotomu tetap yang ditampilkan, bukan avatar piksel.',
      ],
      en: [
        'Account avatars in a retro game-title pixel style, drawn automatically from your name\u2019s initials — shown in the sidebar, Home page, session header, and info panel.',
        'Accounts with a custom photo are unchanged: your photo is still what gets displayed, not the pixel avatar.',
      ],
    },
    {
      version: '1.5.0',
      date: '2026-12-03',
      id: [
        'Notifikasi Windows saat balasan Muse selesai, lengkap dengan penghitung belum dibaca per akun, saklar bisu per akun, dan lencana angka di ikon taskbar.',
        'Tampilan baru ala Hub: sidebar akun di kiri, panel info akun di kanan, dan statistik Beranda. Akun yang balasannya baru selesai otomatis naik ke paling atas daftar, seperti daftar chat.',
        'Mode gelap untuk kerangka aplikasi, mengikuti pilihanmu dan tersimpan.',
      ],
      en: [
        'Windows notifications when a Muse reply finishes, complete with a per-account unread counter, a per-account mute switch, and a number badge on the taskbar icon.',
        'A new Hub-style layout: account sidebar on the left, account info panel on the right, and Home statistics. An account whose reply just finished floats to the top of the list, like a chat list.',
        'Dark mode for the app shell, following your choice and remembered.',
      ],
    },
  ];
  return { ENTRIES };
});
