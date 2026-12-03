// Curated update log for Muse Hub (v1.5.7). Single source of truth for
// the "Catatan Pembaruan / Update Log" panel in Settings: the main
// process require()s this file and the shell page loads it with a
// classic <script> tag (window.MUSE_CHANGELOG). This is hand-written
// release history — never scraped at runtime. Every entry carries the
// same number of bullets in Indonesian (id) and English (en); bug
// fixes start with "Perbaikan:" / "Fix:". Entries stay honest: a
// release that was later replaced keeps its place in the history and
// says so. Sorted newest first — the test suite enforces all of this.
(function (root, factory) {
  const data = factory();
  if (typeof module !== 'undefined' && module.exports) module.exports = data;
  root.MUSE_CHANGELOG = data;
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';
  const ENTRIES = [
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
        'Perbaikan: penyegaran kuota yang sempat gagal total pada pemasangan pertama (cache selalu kosong) kini berjalan — penyebabnya header keamanan yang kurang pada permintaan ke server Muse.',
      ],
      en: [
        'Each account\u2019s token quota now shows on the Home page and in the info panel: subscription plan, weekly usage, and remaining extra tokens — with a Refresh quota button too.',
        'The app is renamed from Muse Multi to Muse Hub. Your accounts, login sessions, and data are completely unchanged.',
        'A new Settings page: developer info, the developer\u2019s social accounts, and source code.',
        'Fix: quota refresh, which failed completely on the first install (the cache stayed empty), now works — the cause was a missing security header on the request to the Muse server.',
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
      version: '1.5.1',
      date: '2026-12-03',
      id: [
        'Perbaikan: upaya pertama memperbaiki notifikasi balasan yang terlewat saat tab akun tidak sedang dilihat — pemantauan balasan dipindah ke proses utama aplikasi.',
        'Catatan jujur: saat diuji langsung di PC, perbaikan ini ternyata belum cukup — balasan masih bisa terlewat. Perbaikannya digantikan oleh pembangunan ulang penuh di v1.5.3.',
      ],
      en: [
        'Fix: a first attempt at repairing reply notifications that were missed while an account tab was not being viewed — reply monitoring moved into the app\u2019s main process.',
        'An honest note: when tested live on a PC, this fix turned out not to be enough — replies could still be missed. It was replaced by the full rebuild in v1.5.3.',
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
