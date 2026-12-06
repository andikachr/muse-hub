package id.gegevision.musehub;

import android.app.Application;
import android.webkit.WebView;

import java.io.BufferedReader;
import java.io.FileReader;

/**
 * Titik kunci isolasi sesi: WebView.setDataDirectorySuffix() WAJIB dipanggil
 * di Application.onCreate() — sebelum WebView apa pun dibuat di proses itu —
 * dan WAJIB dipanggil di SEMUA proses (termasuk proses utama), kalau tidak
 * proses yang kelewat bisa crash saat membuat WebView.
 *
 * Suffix diturunkan secara generik dari nama proses yang sedang berjalan:
 *   proses utama              -> "utama"
 *   <paket>:akun_slot3       -> "akun-slot3"
 * Tiap proses slot dengan begitu memakai folder data WebView sendiri:
 * cookie, localStorage, dan sesi login tidak saling timpa antar slot.
 */
public class HubApplication extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            WebView.setDataDirectorySuffix(suffixUntukProsesIni());
        } catch (Throwable t) {
            // Bila WebView terlanjur terinisialisasi di proses ini, panggilan
            // di atas melempar — jangan bunuh aplikasi karenanya.
        }
    }

    static String suffixUntukProsesIni() {
        String proc = namaProses();
        if (proc != null) {
            int i = proc.lastIndexOf(':');
            if (i >= 0) {
                String tag = proc.substring(i + 1); // mis. "akun_slot3"
                String awalan = "akun_slot";
                if (tag.startsWith(awalan) && tag.length() > awalan.length()) {
                    return "akun-slot" + tag.substring(awalan.length());
                }
            }
        }
        return "utama";
    }

    /** Nama folder data WebView milik satu slot (di bawah data dir aplikasi). */
    static String namaFolderDataSlot(int slot) {
        return "app_webview_akun-slot" + slot;
    }

    private static String namaProses() {
        try {
            String n = Application.getProcessName();
            if (n != null && !n.isEmpty()) return n;
        } catch (Throwable ignored) {
        }
        // Cadangan: baca /proc/self/cmdline.
        try {
            BufferedReader r = new BufferedReader(new FileReader("/proc/self/cmdline"));
            String line = r.readLine();
            r.close();
            if (line != null) {
                int nol = line.indexOf('\0');
                return nol >= 0 ? line.substring(0, nol) : line;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
