package id.gegevision.musehub;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import android.content.MutableContextWrapper;

import org.json.JSONObject;

/**
 * Pemilik tunggal WebView di dalam satu proses akun. WebView TIDAK pernah
 * di-destroy saat user keluar dari jendela akun — ia hanya dilepas dari
 * hierarki view dan ditempel lagi saat jendela dibuka kembali, jadi halaman
 * dan sesi tetap hidup selama prosesnya hidup. Cookie/login awet lebih lama
 * lagi: mereka tersimpan di data directory per-proses (lihat HubApplication).
 *
 * v1.3.0 — runtime ini juga PROBER status akunnya sendiri (mekanisme di
 * MEKANISME-STATISTIK.md): ia memprobe sesi dari DALAM halamannya
 * (probe /api/session + heuristik URL + probe DOM kolom ketik), menyuntik
 * skrip pengamat kuota (Kuota.SKRIP_PENGAMAT) yang melapor balik lewat
 * JavascriptInterface "HubBridge", dan menulis semua hasilnya ke berkas
 * status bersama (StatusAkun) yang dibaca Beranda di proses utama.
 */
public final class AccountRuntime {

    /** Jembatan ke activity yang sedang menampilkan WebView. */
    public interface Host {
        void showPopup(WebView popup);

        void hidePopup(WebView popup);

        void openFileChooser(ValueCallback<Uri[]> callback);

        void requestMicPermission();
    }

    private static AccountRuntime instance;

    public static synchronized AccountRuntime get() {
        if (instance == null) instance = new AccountRuntime();
        return instance;
    }

    private WebView webView;
    private MutableContextWrapper wrapper;
    private Host host;

    // ---- keadaan prober (v1.3.0) ----
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Context appCtx;
    private int slot = 0;
    private boolean muatSekali = false;
    private String loginKeadaan = StatusAkun.LOGIN_TAKJELAS;
    private Kuota.Model kuotaModel;
    private long usahaKuotaTerakhir = 0;
    private boolean proberJalan = false;
    private int generasiProbe = 0;

    private static final long JEDA_PROBE_MS = 45_000L;
    private static final long KUOTA_SEGAR_MS = 5 * 60_000L;
    private static final long KUOTA_COOLDOWN_MS = 60_000L;

    private AccountRuntime() {
    }

    /**
     * Pasang konteks prober: konteks aplikasi + nomor slot proses ini.
     * Dipanggil AccountActivity sebelum obtain(). Memulihkan model kuota
     * terakhir dari berkas status (supaya kegagalan segar berikutnya bisa
     * menandainya stale, bukan menghapusnya) dan menyalakan probe berkala.
     */
    public void pasangKonteks(Context ctx, int nomorSlot) {
        if (ctx == null || nomorSlot <= 0) return;
        appCtx = ctx.getApplicationContext();
        slot = nomorSlot;
        StatusAkun.Laporan lama = StatusAkun.baca(appCtx, slot);
        if (lama.kuota != null) kuotaModel = lama.kuota;
        if (!proberJalan) {
            proberJalan = true;
            handler.postDelayed(lingkarProbe, 3_000L);
        }
    }

    private final Runnable lingkarProbe = new Runnable() {
        @Override
        public void run() {
            probeSekarang();
            handler.postDelayed(this, JEDA_PROBE_MS);
        }
    };

    /** Ambil WebView akun ini; buat + muat muse.ai bila belum ada. */
    public WebView obtain(Activity activity, Host host) {
        this.host = host;
        if (webView == null) {
            wrapper = new MutableContextWrapper(activity);
            webView = new WebView(wrapper);
            configure(webView);
            webView.loadUrl("https://muse.ai");
        } else {
            wrapper.setBaseContext(activity);
            detach(webView);
            // Jendela dibuka lagi: segarkan status + kuota bila waktunya
            // (pola repo D: sinkron ulang saat WebView dibuka kembali).
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    probeSekarang();
                }
            }, 600L);
        }
        return webView;
    }

    /** Lepas WebView dari jendela (tanpa destroy) saat activity selesai. */
    public void release(Activity activity) {
        if (webView != null) detach(webView);
        if (wrapper != null) wrapper.setBaseContext(activity.getApplicationContext());
        host = null;
    }

    public boolean handleBack() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return true;
        }
        return false;
    }

    public void reload() {
        if (webView != null) webView.reload();
    }

    private static void detach(WebView wv) {
        ViewParent p = wv.getParent();
        if (p instanceof ViewGroup) ((ViewGroup) p).removeView(wv);
    }

    // ================= prober status + kuota (v1.3.0) =================

    /** Bridge untuk skrip pengamat kuota di halaman (Kuota.SKRIP_PENGAMAT). */
    private final class JembatanKuota {
        @JavascriptInterface
        public void onKuota(String json) {
            final Kuota.Model m = Kuota.Model.dariPayloadBridge(json);
            if (m == null) return;
            handler.post(new Runnable() {
                @Override
                public void run() {
                    m.fetchedAt = System.currentTimeMillis();
                    m.stale = false;
                    kuotaModel = m;
                    usahaKuotaTerakhir = m.fetchedAt;
                    tulisStatus();
                }
            });
        }
    }

    /**
     * Satu putaran probe:
     * 1) URL login (heuristik desktop) = belum login, terbukti dari URL.
     * 2) Selain itu probe /api/session dari konteks halaman (200/401 =
     *    bukti kuat dua arah); DOM kolom ketik sebagai cadangan.
     * 3) Tulis heartbeat ke berkas status; picu sinkron kuota bila login
     *    terbukti dan model sudah waktunya disegarkan.
     */
    private void probeSekarang() {
        if (webView == null || appCtx == null || slot <= 0) return;
        final int gen = ++generasiProbe;
        String url = webView.getUrl();
        final String urlKini = url == null ? "" : url;
        if (urlLogin(urlKini)) {
            loginKeadaan = StatusAkun.LOGIN_TIDAK;
            tulisStatus();
            return;
        }
        if (!urlKini.contains("muse.ai")) {
            // Di luar muse.ai tidak ada yang bisa dibuktikan sesi ini.
            tulisStatus();
            return;
        }
        webView.evaluateJavascript(Kuota.SKRIP_PROBE_SESI, null);
        jajakSesi(gen, 10);
    }

    private void jajakSesi(final int gen, final int sisa) {
        if (webView == null || gen != generasiProbe) return;
        if (sisa <= 0) {
            probeDom(gen);
            return;
        }
        webView.evaluateJavascript(Kuota.ekspresiBaca("__hubSesi"),
                new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String nilai) {
                        if (gen != generasiProbe) return;
                        String isi = uraiJs(nilai);
                        if (isi.isEmpty() || "run".equals(isi)) {
                            handler.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    jajakSesi(gen, sisa - 1);
                                }
                            }, 500L);
                            return;
                        }
                        try {
                            JSONObject o = new JSONObject(isi);
                            int http = o.optInt("http", 0);
                            if (http == 200) {
                                loginKeadaan = StatusAkun.LOGIN_YA;
                                sesudahLoginTerbukti();
                                tulisStatus();
                                return;
                            }
                            if (http == 401) {
                                loginKeadaan = StatusAkun.LOGIN_TIDAK;
                                tulisStatus();
                                return;
                            }
                        } catch (Throwable ignored) {
                        }
                        probeDom(gen);
                    }
                });
    }

    private void probeDom(final int gen) {
        if (webView == null || gen != generasiProbe) return;
        webView.evaluateJavascript(Kuota.SKRIP_PROBE_LOGIN,
                new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String nilai) {
                        if (gen != generasiProbe) return;
                        String hasil = uraiJs(nilai);
                        if (StatusAkun.LOGIN_YA.equals(hasil)) {
                            loginKeadaan = StatusAkun.LOGIN_YA;
                            sesudahLoginTerbukti();
                        } else if (StatusAkun.LOGIN_TIDAK.equals(hasil)) {
                            loginKeadaan = StatusAkun.LOGIN_TIDAK;
                        } else {
                            loginKeadaan = StatusAkun.LOGIN_TAKJELAS;
                        }
                        tulisStatus();
                    }
                });
    }

    /** Login terbukti: picu skrip pengamat kuota bila model belum ada /
     *  sudah berumur > 5 menit (kebijakan segar desktop), dengan jeda
     *  usaha minimum supaya kegagalan tidak diputar rapat. */
    private void sesudahLoginTerbukti() {
        if (webView == null) return;
        long now = System.currentTimeMillis();
        boolean waktunya = kuotaModel == null
                || now - kuotaModel.fetchedAt > KUOTA_SEGAR_MS;
        if (!waktunya) return;
        if (now - usahaKuotaTerakhir < KUOTA_COOLDOWN_MS) return;
        usahaKuotaTerakhir = now;
        webView.evaluateJavascript(
                "window.__hubSyncKuota && window.__hubSyncKuota()", null);
        // Bila sesudah 20 detik belum ada model baru dan model lama ada,
        // tandai lama sebagai stale (kejujuran desktop B.4).
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (kuotaModel != null && !kuotaModel.stale
                        && System.currentTimeMillis() - kuotaModel.fetchedAt
                        > KUOTA_SEGAR_MS) {
                    kuotaModel.stale = true;
                    tulisStatus();
                }
            }
        }, 20_000L);
    }

    private void tulisStatus() {
        if (appCtx == null || slot <= 0) return;
        String url = webView != null && webView.getUrl() != null
                ? webView.getUrl() : "";
        StatusAkun.tulis(appCtx, slot, muatSekali, loginKeadaan, url, kuotaModel);
    }

    /** Heuristik URL halaman login — pola desktop main.js needsLogin. */
    private static boolean urlLogin(String url) {
        if (url == null) return false;
        String u = url.toLowerCase();
        return u.contains("login") || u.contains("signin")
                || u.contains("sign-in") || u.contains("/auth");
    }

    /** Kupas pembungkus JSON hasil evaluateJavascript (pola unquote
     *  repo referensi): '"ya"' -> ya, 'null'/kosong -> "". */
    private static String uraiJs(String v) {
        if (v == null) return "";
        v = v.trim();
        if (v.equals("null")) return "";
        if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) {
            try {
                return new JSONObject("{\"v\":" + v + "}").optString("v", "");
            } catch (Throwable t) {
                return v.substring(1, v.length() - 1);
            }
        }
        return v;
    }

    // ================= konfigurasi WebView =================

    private void configure(final WebView wv) {
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSupportMultipleWindows(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(wv, true);

        wv.addJavascriptInterface(new JembatanKuota(), "HubBridge");

        wv.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                muatSekali = true;
                if (url != null && url.contains("muse.ai")) {
                    // Suntik skrip pengamat kuota (idempoten per dokumen)
                    // lalu probe status sesudah halaman agak mapan.
                    view.evaluateJavascript(Kuota.SKRIP_PENGAMAT, null);
                }
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        probeSekarang();
                    }
                }, 800L);
            }
        });

        wv.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent, String contentDisposition,
                                        String mimeType, long contentLength) {
                try {
                    Context ctx = wv.getContext();
                    String nama = URLUtil.guessFileName(url, contentDisposition, mimeType);
                    DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
                    req.setMimeType(mimeType);
                    req.addRequestHeader("User-Agent", userAgent);
                    String cookie = CookieManager.getInstance().getCookie(url);
                    if (cookie != null) req.addRequestHeader("Cookie", cookie);
                    req.setNotificationVisibility(
                            DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                    req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, nama);
                    DownloadManager dm =
                            (DownloadManager) ctx.getSystemService(Context.DOWNLOAD_SERVICE);
                    if (dm != null) dm.enqueue(req);
                    Toast.makeText(ctx, "Unduhan dimulai: " + nama, Toast.LENGTH_SHORT).show();
                } catch (Throwable t) {
                    Toast.makeText(wv.getContext(), "Unduhan gagal dimulai",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });

        wv.setWebChromeClient(new WebChromeClient() {
            // Popup (mis. jendela login OAuth) dibuka sebagai WebView lapis
            // di jendela yang sama, bukan browser luar — supaya cookie-nya
            // tetap satu profil dengan akun ini.
            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog,
                                          boolean isUserGesture, Message resultMsg) {
                if (host == null) return false;
                WebView popup = new WebView(view.getContext());
                WebSettings ps = popup.getSettings();
                ps.setJavaScriptEnabled(true);
                ps.setDomStorageEnabled(true);
                ps.setJavaScriptCanOpenWindowsAutomatically(true);
                ps.setSupportMultipleWindows(true);
                CookieManager.getInstance().setAcceptThirdPartyCookies(popup, true);
                popup.setWebViewClient(new WebViewClient());
                popup.setWebChromeClient(new WebChromeClient() {
                    @Override
                    public void onCloseWindow(WebView window) {
                        if (host != null) host.hidePopup(window);
                    }
                });
                host.showPopup(popup);
                WebView.WebViewTransport transport =
                        (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(popup);
                resultMsg.sendToTarget();
                return true;
            }

            @Override
            public boolean onShowFileChooser(WebView webView,
                                             ValueCallback<Uri[]> filePathCallback,
                                             FileChooserParams fileChooserParams) {
                if (host == null) return false;
                host.openFileChooser(filePathCallback);
                return true;
            }

            // Izin mikrofon hanya untuk muse.ai (dikte situs) dan hanya bila
            // izin RECORD_AUDIO aplikasi sudah diberikan user.
            @Override
            public void onPermissionRequest(PermissionRequest request) {
                boolean audio = false;
                for (String r : request.getResources()) {
                    if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) audio = true;
                }
                String origin = request.getOrigin() != null
                        ? request.getOrigin().toString() : "";
                if (audio && origin.contains("muse.ai")) {
                    Context ctx = wv.getContext();
                    if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                            == PackageManager.PERMISSION_GRANTED) {
                        request.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                        return;
                    }
                    if (host != null) host.requestMicPermission();
                }
                request.deny();
            }
        });
    }
}
