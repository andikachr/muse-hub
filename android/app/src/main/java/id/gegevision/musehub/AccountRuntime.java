package id.gegevision.musehub;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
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

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Pemilik tunggal WebView di dalam satu proses akun. WebView TIDAK pernah
 * di-destroy saat user keluar dari jendela akun — ia hanya dilepas dari
 * hierarki view dan ditempel lagi saat jendela dibuka kembali, jadi halaman
 * dan sesi tetap hidup selama prosesnya hidup. Cookie/login awet lebih lama
 * lagi: mereka tersimpan di data directory per-proses (lihat HubApplication).
 * Pengecualian yang disengaja (Task 8): `cool()` menghancurkan WebView saat
 * slot didinginkan (tutup manual dari seksi Sesi / prune warm-cap 3) —
 * cookie tetap awet karena yang dihancurkan hanya WebView-nya, dan
 * `obtain()` membuat ulang malas saat slot dibuka lagi.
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

    /**
     * Skrip snapshot feed (Task 12): port `buildSnapshotScript` dari
     * `lib/reply-inject.js` desktop — baca sinyal halaman muse.ai yang
     * sama (#hatch-chat-scroll + tombol Stop yang persis). Dijalankan
     * lewat evaluateJavascript; hasilnya JSON.stringify dari
     * {stopPresent, textLength, snippet}: textLength -1 bila tidak ada
     * feed di halaman, snippet = ekor teks (maks. 140 karakter,
     * whitespace diratakan). JSON.stringify dipakai supaya hasil
     * callback-nya string JSON yang bisa dikupas `uraiJs()` (pola
     * `Kuota.ekspresiBaca`).
     */
    public static final String SKRIP_SNAPSHOT_FEED =
            "(function(){"
                    + "var STOP_EXACT=['stop','stop generating','berhenti','hentikan'];"
                    + "function stopPresent(){"
                    + "var els=document.querySelectorAll('button,[role=\"button\"]');"
                    + "for(var i=0;i<els.length;i++){"
                    + "var el=els[i];"
                    + "var labels=[el.getAttribute('aria-label'),el.getAttribute('title'),el.textContent];"
                    + "for(var j=0;j<labels.length;j++){"
                    + "var t=(labels[j]||'').trim().toLowerCase();"
                    + "if(STOP_EXACT.indexOf(t)>=0)return true;}}"
                    + "return false;}"
                    + "function feedText(){"
                    + "var feed=document.getElementById('hatch-chat-scroll');"
                    + "if(feed)return feed.innerText||'';"
                    + "var main=document.querySelector('main');"
                    + "return main?(main.innerText||''):null;}"
                    + "var text=feedText();"
                    + "return JSON.stringify({stopPresent:stopPresent(),"
                    + "textLength:text===null?-1:text.length,"
                    + "snippet:text===null?'':text.replace(/\\s+/g,' ').trim().slice(-140)});"
                    + "})()";

    // ---- keadaan pengawas pesan (Task 12) ----
    private PengawasPesan.Baseline baselinePengawas;
    private long pesanTerakhirMs = 0;
    private boolean keadaanPengawasDimuat = false;
    private boolean snapshotTerbang = false;

    /**
     * Skrip pindai avatar (Task 18): port `lib/avatar-score.js`
     * desktop (Task 17) ke dalam halaman — pindai semua `<img>`,
     * skor tiap kandidat (di header +40, bisa diklik +30, kata
     * "avatar" +25 / "profile" +15, kanan-atas +30, zona dekat +10,
     * persegi 20-120px +10; terlalu kecil -20, terlalu besar -10),
     * lalu laporkan SATU pemenang ke `HubBridge.onAvatar(url)`.
     * Pemenang harus skor >= 40 DAN punya minimal satu sinyal kuat
     * (header+klik / kata kunci / kanan-atas) — logo header
     * sendirian tidak pernah jadi avatar. Hanya jalan di hostname
     * `muse.ai` persis; URL pemenang dicek ulang di sisi Java
     * (`isMuseAvatarUrl`) sebelum disimpan. Idempoten per URL:
     * URL yang sama tidak dilaporkan dua kali
     * (`window.__hubAvatarTerakhir`).
     */
    public static final String SKRIP_PINDAT_AVATAR =
            "(function(){"
                    + "if(!location.hostname||location.hostname!=='muse.ai')return;"
                    + "if(!window.HubBridge||!window.HubBridge.onAvatar)return;"
                    + "var MIN=40;"
                    + "function skor(d,r,vw,vh){"
                    + "var s=0;"
                    + "if(d.inHeader)s+=40;"
                    + "if(d.clickable)s+=30;"
                    + "var t=d.text||'';"
                    + "if(t.indexOf('avatar')>=0)s+=25;"
                    + "else if(t.indexOf('profile')>=0)s+=15;"
                    + "var cx=r.left+r.width/2,cy=r.top+r.height/2;"
                    + "if(cx>=vw*0.75&&cy<=vh*0.15)s+=30;"
                    + "else if(cx>=vw*0.6&&cy<=vh*0.3)s+=10;"
                    + "var ratio=r.width/r.height;"
                    + "if(ratio>=0.7&&ratio<=1.4&&r.width>=20&&r.height>=20"
                    + "&&r.width<=120&&r.height<=120)s+=10;"
                    + "else if(r.width<16||r.height<16)s-=20;"
                    + "else if(Math.max(r.width,r.height)>200)s-=10;"
                    + "return s;}"
                    + "function kuat(d,r,vw,vh){"
                    + "var t=d.text||'';"
                    + "if(t.indexOf('avatar')>=0||t.indexOf('profile')>=0)return true;"
                    + "if(d.inHeader&&d.clickable)return true;"
                    + "var cx=r.left+r.width/2,cy=r.top+r.height/2;"
                    + "return cx>=vw*0.6&&cy<=vh*0.3;}"
                    + "function kelas(el){"
                    + "return (el&&typeof el.className==='string')?el.className:'';}"
                    + "var vw=window.innerWidth||1280,vh=window.innerHeight||800;"
                    + "var imgs=document.images||[];"
                    + "var terbaik=null,skorTerbaik=-1;"
                    + "for(var i=0;i<imgs.length;i++){"
                    + "var el=imgs[i];"
                    + "var src=el.currentSrc||el.src||'';"
                    + "if(!/^https?:\\/\\//i.test(src))continue;"
                    + "var r=el.getBoundingClientRect();"
                    + "var w=r.width||el.naturalWidth||0;"
                    + "var h=r.height||el.naturalHeight||0;"
                    + "if(w<=0||h<=0)continue;"
                    + "var teks=((el.getAttribute('alt')||'')+' '+kelas(el)+' '"
                    + "+(el.getAttribute('aria-label')||''));"
                    + "var induk=el.parentElement;"
                    + "if(induk)teks+=' '+kelas(induk)+' '+(induk.id||'');"
                    + "var d={inHeader:!!el.closest('header'),"
                    + "clickable:!!el.closest('a,button,[role=\"button\"]'),"
                    + "text:teks.toLowerCase()};"
                    + "var rr={left:r.left,top:r.top,width:w,height:h};"
                    + "var s=skor(d,rr,vw,vh);"
                    + "if(s<MIN)continue;"
                    + "if(!kuat(d,rr,vw,vh))continue;"
                    + "if(s>skorTerbaik){skorTerbaik=s;terbaik=src;}}"
                    + "if(terbaik&&window.__hubAvatarTerakhir!==terbaik){"
                    + "window.__hubAvatarTerakhir=terbaik;"
                    + "window.HubBridge.onAvatar(terbaik);}"
                    + "})()";

    /**
     * Gerbang hostname avatar scrape (Task 18) — port
     * `isMuseAvatarUrl` desktop (Task 17): hanya URL http(s) dengan
     * hostname `muse.ai` PERSIS yang boleh disimpan sebagai avatar.
     * Subdomain (CDN yang tidak dikendalikan aplikasi), host lain,
     * `data:`, dan URL relatif semuanya ditolak. Logika murni, bisa
     * diuji JVM (`PolishTest`).
     */
    public static boolean isMuseAvatarUrl(String url) {
        if (url == null || url.isEmpty()) return false;
        try {
            java.net.URI u = new java.net.URI(url.trim());
            String skema = u.getScheme();
            if (skema == null) return false;
            if (!"https".equalsIgnoreCase(skema)
                    && !"http".equalsIgnoreCase(skema)) {
                return false;
            }
            return "muse.ai".equals(u.getHost());
        } catch (Throwable t) {
            return false;
        }
    }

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

    /** Ambil WebView akun ini; buat + muat muse.ai bila belum ada.
     *  Sekali diambil, slot ini hangat: `Hangat.tandai` mencatatnya
     *  (MRU) supaya seksi Sesi + prune cap-3 (Task 8) melihatnya. */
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
        if (appCtx != null && slot > 0) {
            Hangat.tandai(appCtx.getFilesDir(), slot, System.currentTimeMillis());
        }
        return webView;
    }

    /** Lepas WebView dari jendela (tanpa destroy) saat activity selesai. */
    public void release(Activity activity) {
        if (webView != null) detach(webView);
        if (wrapper != null) wrapper.setBaseContext(activity.getApplicationContext());
        host = null;
    }

    /**
     * Dinginkan slot ini (Task 8): hentikan prober, lepas WebView dari
     * hierarki, `destroy()`, lalu hapus entri hangatnya. Cookie/login
     * TIDAK dihapus — mereka tersimpan di data directory per-proses
     * (lihat HubApplication) dan tetap ada untuk WebView berikutnya,
     * yang dibuat ulang malas oleh `obtain()`. Panggil dari thread
     * utama (WebView.destroy wajib di UI thread).
     *
     * Menolak (false, WebView tetap hangat) bila slot sedang
     * mengirim/relay: bel ruang tertunda, atau Broadcast sedang
     * mengirim untuk slot ini — korban prune tidak pernah
     * menghancurkan kirim yang sedang berjalan (review focus 3).
     * Entri hangat tetap dihapus bila tidak ada WebView (entri basi
     * dari proses yang sudah mati).
     */
    public boolean cool() {
        if (appCtx != null && slot > 0) {
            if (!RuangObrolan.belTertunda(appCtx, slot).isEmpty()) return false;
            for (BroadcastJob j : BroadcastJob.belumSelesai(appCtx.getFilesDir())) {
                if (BroadcastJob.STATUS_MENGIRIM.equals(j.statusSlot(slot))) return false;
            }
        }
        // Prober tidak boleh jalan di WebView yang sudah di-destroy:
        // hentikan lingkar + semua jajak/probe tertunda, dan naikkan
        // generasi supaya callback probe yang sedang terbang gugur.
        // PasangKonteks menyalakan lingkar lagi saat slot dibuka ulang.
        handler.removeCallbacks(lingkarProbe);
        handler.removeCallbacksAndMessages(null);
        proberJalan = false;
        generasiProbe++;
        boolean ada = webView != null;
        if (webView != null) {
            detach(webView);
            try {
                webView.destroy();
            } catch (Throwable ignored) {
            }
            webView = null;
        }
        wrapper = null;
        host = null;
        muatSekali = false;
        loginKeadaan = StatusAkun.LOGIN_TAKJELAS;
        // Pengawas pesan (Task 12): callback snapshot yang sedang
        // terbang gugur lewat generasi; keadaan dimuat ulang dari
        // berkas saat slot dibuka lagi (baseline di berkas tetap ada).
        snapshotTerbang = false;
        keadaanPengawasDimuat = false;
        baselinePengawas = null;
        if (appCtx != null && slot > 0) Hangat.hapus(appCtx.getFilesDir(), slot);
        return ada;
    }

    public boolean handleBack() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return true;
        }
        return false;
    }

    /**
     * Kirim satu pesan lewat WebView slot ini (Task 4 — pemakai pertama
     * KirimOtomatis). Dipanggil AccountActivity mode tersembunyi dengan
     * teks dari berkas job Broadcast. Tanpa WebView (belum obtain) =
     * gagal `not-sent`, bukan crash.
     */
    public void kirimPesan(String teks, KirimOtomatis.Callback cb) {
        if (cb == null) return;
        if (webView == null) {
            cb.hasil(false, null, KirimOtomatis.ALASAN_NOT_SENT);
            return;
        }
        KirimOtomatis.kirim(webView, teks, cb);
    }

    /**
     * True bila WebView sudah selesai memuat halaman saat ini
     * (progress 100). Dipakai mode tersembunyi Broadcast untuk menunggu
     * halaman dingin sebelum memanggil kirimPesan — detect KirimOtomatis
     * sendiri hanya mengulang 34 kali, jadi halaman yang belum termuat
     * bisa dilaporkan `no-composer` terlalu dini.
     */
    public boolean webViewSiap() {
        return webView != null && webView.getProgress() >= 100;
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
            // Tanpa model DAN tanpa tangkapan, tidak ada yang bisa disimpan.
            if (m == null && (json == null || json.indexOf("tangkapan") == -1)) {
                return;
            }
            handler.post(new Runnable() {
                @Override
                public void run() {
                    // Tangkapan mentah probe (Task 10): ditulis walau
                    // modelnya null — justru tangkapan tanpa persenlah
                    // yang menjelaskan kenapa probe tidak menemukan
                    // apa-apa. Diagnostik.tulis memvalidasi sumber/teks.
                    try {
                        JSONObject o = new JSONObject(json);
                        JSONObject cap = o.optJSONObject("tangkapan");
                        if (cap != null && appCtx != null && slot > 0) {
                            String teksCap = cap.optString("teks", "");
                            if (!teksCap.isEmpty()) {
                                Diagnostik.tulis(appCtx.getFilesDir(), slot,
                                        cap.optString("sumber", ""), teksCap,
                                        System.currentTimeMillis());
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                    if (m == null) return;
                    m.fetchedAt = System.currentTimeMillis();
                    m.stale = false;
                    kuotaModel = m;
                    usahaKuotaTerakhir = m.fetchedAt;
                    tulisStatus();
                }
            });
        }

        /**
         * Avatar scrape (Task 18): terima URL pemenang dari skrip
         * pindai di halaman; tolak bila hostname bukan `muse.ai`
         * persis, lalu simpan ke roster slot ini. Dipanggil dari
         * thread bridge WebView — pekerjaan berkas dipindah ke
         * handler utama (pola onKuota di atas). URL yang sama dengan
         * yang sudah tersimpan tidak ditulis ulang; cache bitmap
         * lama dihapus supaya URL baru dimuat ulang Beranda.
         */
        @JavascriptInterface
        public void onAvatar(final String url) {
            if (!isMuseAvatarUrl(url)) return;
            handler.post(new Runnable() {
                @Override
                public void run() {
                    if (appCtx == null || slot <= 0) return;
                    try {
                        Roster r = Roster.muat(appCtx);
                        Roster.Entri e = r.cari(slot);
                        if (e == null) return;
                        if (url.equals(e.avatarUrl)) return;
                        e.avatarUrl = url;
                        r.simpan(appCtx);
                        File lama = new File(appCtx.getFilesDir(),
                                "avatar-cache-slot" + slot + ".jpg");
                        if (lama.isFile()) lama.delete();
                    } catch (Throwable ignored) {
                    }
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

    /** Login terbukti: evaluasi snapshot feed pengawas pesan baru
     *  (Task 12), pindai avatar halaman (Task 18), lalu picu skrip
     *  pengamat kuota bila model belum ada /
     *  sudah berumur > 5 menit (kebijakan segar desktop), dengan jeda
     *  usaha minimum supaya kegagalan tidak diputar rapat. */
    private void sesudahLoginTerbukti() {
        if (webView == null) return;
        evaluasiSnapshotFeed();
        pindaiAvatar();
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

    /** Pindai avatar halaman (Task 18): jalankan SKRIP_PINDAT_AVATAR
     *  di WebView; pemenang (bila ada) melapor balik lewat
     *  `HubBridge.onAvatar`. Hanya dipanggil sesudah login terbukti
     *  — halaman login tidak pernah dipindai. */
    private void pindaiAvatar() {
        if (webView == null) return;
        try {
            webView.evaluateJavascript(SKRIP_PINDAT_AVATAR, null);
        } catch (Throwable ignored) {
        }
    }

    private void tulisStatus() {
        if (appCtx == null || slot <= 0) return;
        String url = webView != null && webView.getUrl() != null
                ? webView.getUrl() : "";
        StatusAkun.tulis(appCtx, slot, muatSekali, loginKeadaan, url, kuotaModel);
    }

    // ================= pengawas pesan baru (Task 12) =================

    /**
     * Satu evaluasi snapshot feed: baca cuplikan feed dari halaman,
     * bandingkan dengan baseline lewat PengawasPesan, simpan baseline
     * baru — lalu, bila event DAN semua gerbang lolos, kirim
     * notifikasi pesan baru + chime.
     *
     * Gerbang notifikasi: jendela akun tidak sedang tampil
     * (host == null) — yang sedang menatap jendelanya tidak perlu
     * diberitahu; toggle "Notifikasi pesan akun" aktif (baca segar
     * dari berkas, default mati); cooldown 5 menit per slot lewat.
     * Dievaluasi HANYA bila login terbukti `ya` (pemanggil
     * menjaminnya: `sesudahLoginTerbukti` + `onPageFinished`) —
     * halaman login bukan pesan baru, dan feed-nya tidak pernah
     * dijadikan baseline.
     *
     * Satu evaluasi dalam penerbangan menahan evaluasi berikutnya
     * (bendera snapshotTerbang); callback yang generasinya sudah
     * lewat (probe baru / cool) gugur diam-diam.
     */
    private void evaluasiSnapshotFeed() {
        if (webView == null || appCtx == null || slot <= 0) return;
        if (snapshotTerbang) return;
        snapshotTerbang = true;
        final int gen = generasiProbe;
        webView.evaluateJavascript(SKRIP_SNAPSHOT_FEED,
                new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String nilai) {
                        snapshotTerbang = false;
                        if (gen != generasiProbe || webView == null) return;
                        try {
                            String isi = uraiJs(nilai);
                            if (isi.isEmpty()) return;
                            JSONObject o = new JSONObject(isi);
                            PengawasPesan.Cuplikan sampel =
                                    new PengawasPesan.Cuplikan(
                                            o.optInt("textLength", -1),
                                            o.optString("snippet", ""),
                                            o.optBoolean("stopPresent", false));
                            muatKeadaanPengawas();
                            PengawasPesan.Event event = PengawasPesan.amati(
                                    baselinePengawas, sampel);
                            simpanKeadaanPengawas();
                            if (event == null) return;
                            if (host != null) return;
                            Preferensi.muat(appCtx);
                            if (!Preferensi.notifikasiPesan) return;
                            long now = System.currentTimeMillis();
                            if (!Preferensi.bolehPesan(pesanTerakhirMs, now)) {
                                return;
                            }
                            pesanTerakhirMs = now;
                            simpanKeadaanPengawas();
                            Notifikasi.pesanBaru(appCtx, slot, namaSlot(),
                                    event.snippet);
                        } catch (Throwable ignored) {
                        }
                    }
                });
    }

    /** Nama tampilan slot dari Roster; "Slot N" bila tidak ada. */
    private String namaSlot() {
        try {
            Roster.Entri e = Roster.muat(appCtx).cari(slot);
            if (e != null && e.nama != null && !e.nama.trim().isEmpty()) {
                return e.nama;
            }
        } catch (Throwable ignored) {
        }
        return "Slot " + slot;
    }

    /** Berkas keadaan pengawas: `status/pengawas-slot<N>.json`. */
    private File berkasPengawas() {
        return new File(new File(appCtx.getFilesDir(), "status"),
                "pengawas-slot" + slot + ".json");
    }

    /**
     * Muat baseline + waktu notifikasi terakhir dari berkas keadaan
     * pengawas (malas, sekali per hidup slot; cool() mereset bendera
     * supaya dibuka lagi dari berkas). Berkas tidak ada / rusak =
     * baseline kosong (sampel pertama diadopsi diam-diam oleh
     * PengawasPesan, bukan event palsu).
     */
    private void muatKeadaanPengawas() {
        if (keadaanPengawasDimuat) return;
        keadaanPengawasDimuat = true;
        baselinePengawas = new PengawasPesan.Baseline();
        pesanTerakhirMs = 0;
        try {
            File f = berkasPengawas();
            if (!f.isFile()) return;
            byte[] data = new byte[(int) f.length()];
            FileInputStream in = new FileInputStream(f);
            int terbaca = 0;
            while (terbaca < data.length) {
                int n = in.read(data, terbaca, data.length - terbaca);
                if (n < 0) break;
                terbaca += n;
            }
            in.close();
            JSONObject o = new JSONObject(
                    new String(data, 0, terbaca, StandardCharsets.UTF_8));
            JSONObject bl = o.optJSONObject("baseline");
            if (bl != null) {
                baselinePengawas = PengawasPesan.Baseline.dariJson(bl);
            }
            pesanTerakhirMs = Math.max(0, o.optLong("pesanTerakhirMs", 0));
        } catch (Throwable ignored) {
            // Berkas rusak -> baseline kosong; jangan bunuh prober.
            baselinePengawas = new PengawasPesan.Baseline();
            pesanTerakhirMs = 0;
        }
    }

    /** Simpan baseline + waktu notifikasi terakhir ke berkas keadaan. */
    private void simpanKeadaanPengawas() {
        if (appCtx == null || slot <= 0 || baselinePengawas == null) return;
        try {
            JSONObject o = new JSONObject();
            o.put("baseline", baselinePengawas.keJson());
            o.put("pesanTerakhirMs", pesanTerakhirMs);
            File f = berkasPengawas();
            File dir = f.getParentFile();
            if (dir != null && !dir.isDirectory()) dir.mkdirs();
            FileOutputStream out = new FileOutputStream(f);
            out.write(o.toString().getBytes(StandardCharsets.UTF_8));
            out.close();
        } catch (Throwable ignored) {
        }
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

    // ================= log unduhan (Task 14) =================

    /**
     * Segarkan status entri `mengunduh` di log lewat DownloadManager.Query.
     * Dipanggil proses utama dari MainActivity.onResume() dan
     * LogUnduhanActivity.onResume() — proses akun tidak memanggilnya
     * (query dibaca dari berkas bersama yang sama).
     *
     * - STATUS_SUCCESSFUL -> `selesai`.
     * - STATUS_FAILED -> `gagal` + sebab dari COLUMN_REASON (nama kode
     *   ERROR_* platform; bila kolom/kode tak ada -> `tidak diketahui`).
     * - RUNNING / PENDING / PAUSED -> tetap `mengunduh`.
     * - Id tidak dikenal DownloadManager lagi (baris query kosong —
     *   unduhan dihapus / tidak pernah ada) -> `gagal` dengan sebab
     *   `tidak diketahui`: unduhan itu tidak akan pernah selesai,
     *   jadi membiarkannya `mengunduh` selamanya justru menyesatkan.
     * Entri terminal tidak pernah ditimpa (dijaga LogUnduhan.perbarui).
     * Tanpa entri `mengunduh`, langsung kembali tanpa query.
     */
    public static void segarkanStatusUnduhan(Context ctx) {
        if (ctx == null) return;
        File filesDir = ctx.getFilesDir();
        List<LogUnduhan.Entri> semua = LogUnduhan.baca(filesDir);
        boolean adaMengunduh = false;
        for (LogUnduhan.Entri e : semua) {
            if (LogUnduhan.STATE_MENGUNDUH.equals(e.state)) {
                adaMengunduh = true;
                break;
            }
        }
        if (!adaMengunduh) return;
        DownloadManager dm =
                (DownloadManager) ctx.getSystemService(Context.DOWNLOAD_SERVICE);
        if (dm == null) return;
        for (LogUnduhan.Entri e : semua) {
            if (!LogUnduhan.STATE_MENGUNDUH.equals(e.state)) continue;
            Cursor c = null;
            try {
                c = dm.query(new DownloadManager.Query().setFilterById(e.id));
                if (c == null || !c.moveToFirst()) {
                    LogUnduhan.perbarui(filesDir, e.id, LogUnduhan.STATE_GAGAL,
                            LogUnduhan.SEBAB_TIDAK_DIKETAHUI);
                    continue;
                }
                int status = c.getInt(c.getColumnIndexOrThrow(
                        DownloadManager.COLUMN_STATUS));
                if (status == DownloadManager.STATUS_SUCCESSFUL) {
                    LogUnduhan.perbarui(filesDir, e.id,
                            LogUnduhan.STATE_SELESAI, null);
                } else if (status == DownloadManager.STATUS_FAILED) {
                    int kolomSebab = c.getColumnIndex(
                            DownloadManager.COLUMN_REASON);
                    int kode = kolomSebab >= 0 ? c.getInt(kolomSebab) : -1;
                    LogUnduhan.perbarui(filesDir, e.id,
                            LogUnduhan.STATE_GAGAL,
                            LogUnduhan.sebabDariKode(kode));
                }
                // RUNNING / PENDING / PAUSED -> tetap mengunduh.
            } catch (Throwable ignored) {
            } finally {
                if (c != null) c.close();
            }
        }
    }

    /** Catat awal unduhan (state `mengunduh`) ke log; diam bila konteks
     *  prober / nomor slot belum dipasang (tidak bisa diatribusikan). */
    private void catatMulaiUnduhan(long id, String nama, String url) {
        if (appCtx == null || slot <= 0) return;
        LogUnduhan.tambah(appCtx.getFilesDir(),
                new LogUnduhan.Entri(id, slot, nama, url,
                        LogUnduhan.STATE_MENGUNDUH, null,
                        System.currentTimeMillis()));
    }

    /**
     * Catat unduhan yang gagal dimulai (tanpa id DownloadManager): id
     * sintetis negatif `-System.currentTimeMillis()` supaya tidak pernah
     * bertabrakan dengan id asli, dan entri sudah terminal `gagal`
     * sehingga tidak pernah diperbarui query. Sebab null/kosong ->
     * `tidak diketahui`, bukan karangan.
     */
    private void catatGagalMulai(String nama, String url, String sebab) {
        if (appCtx == null || slot <= 0) return;
        if (nama == null || nama.isEmpty()) nama = namaDariUrl(url);
        if (nama == null || nama.isEmpty()) return;
        if (url == null || url.isEmpty()) return;
        if (sebab == null || sebab.isEmpty()) {
            sebab = LogUnduhan.SEBAB_TIDAK_DIKETAHUI;
        }
        LogUnduhan.tambah(appCtx.getFilesDir(),
                new LogUnduhan.Entri(-System.currentTimeMillis(), slot, nama,
                        url, LogUnduhan.STATE_GAGAL, sebab,
                        System.currentTimeMillis()));
    }

    /** Nama berkas dari ekor URL (tanpa query); "tidak diketahui" bila
     *  tidak ada ekor yang bisa dipakai. */
    private static String namaDariUrl(String url) {
        if (url == null || url.isEmpty()) return "tidak diketahui";
        int potong = url.lastIndexOf('/');
        String ekor = potong >= 0 && potong + 1 < url.length()
                ? url.substring(potong + 1) : url;
        int tanya = ekor.indexOf('?');
        if (tanya >= 0) ekor = ekor.substring(0, tanya);
        return ekor.isEmpty() ? "tidak diketahui" : ekor;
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
                // Pengawas pesan (Task 12): evaluasi snapshot saat
                // halaman selesai dimuat — hanya bila login sudah
                // terbukti dari probe sebelumnya (halaman login tidak
                // dievaluasi). Probe 800 ms di bawah tetap jalan dan
                // mengevaluasi lagi sesudah login terbukti.
                if (StatusAkun.LOGIN_YA.equals(loginKeadaan)) {
                    evaluasiSnapshotFeed();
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
                // Log unduhan (Task 14): catat awal `mengunduh` dengan id
                // DownloadManager; status diperbarui ke `selesai`/`gagal`
                // lewat query saat Beranda / layar log dibuka (lihat
                // segarkanStatusUnduhan). Perilaku unduh tidak berubah:
                // tetap DownloadManager + toast yang sama.
                //
                // Blob: DownloadManager hanya menerima http/https, dan
                // isi blob TIDAK bisa diambil tanpa hook `fetch` global
                // (dilarang plan — terlalu invasif; tidak ada jembatan
                // HubBridge.onBlobChunk). Bila listener menerima URL
                // `blob:`, catat `gagal` dengan sebab jujur, jangan
                // pura-pura mengunduh.
                String nama = null;
                try {
                    Context ctx = wv.getContext();
                    nama = URLUtil.guessFileName(url, contentDisposition, mimeType);
                    if (url != null && url.startsWith("blob:")) {
                        catatGagalMulai(nama, url,
                                LogUnduhan.SEBAB_BLOB_TIDAK_DIDUKUNG);
                        Toast.makeText(ctx, "Unduhan gagal dimulai",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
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
                    long id = dm != null ? dm.enqueue(req) : -1;
                    if (id < 0) {
                        throw new IllegalStateException("DownloadManager tidak tersedia");
                    }
                    catatMulaiUnduhan(id, nama, url);
                    Toast.makeText(ctx, "Unduhan dimulai: " + nama, Toast.LENGTH_SHORT).show();
                } catch (Throwable t) {
                    // Gagal dimulai (termasuk enqueue yang menolak URL):
                    // catat sebabnya (nama kelas exception) di log,
                    // bukan pura-pura berhasil.
                    String sebab = t != null && t.getClass() != null
                            ? t.getClass().getSimpleName() : null;
                    catatGagalMulai(nama, url, sebab);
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
