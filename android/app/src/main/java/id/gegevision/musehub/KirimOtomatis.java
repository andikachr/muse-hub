package id.gegevision.musehub;

import android.os.Handler;
import android.os.Looper;
import android.webkit.ValueCallback;
import android.webkit.WebView;

import org.json.JSONObject;

/**
 * KirimOtomatis — mesin kirim pesan di WebView slot (Task 3 ATM Musenatix).
 *
 * State machine di Java (Handler + evaluateJavascript berantai):
 * detect -> kirim (insert -> send -> verify, di dalam SKRIP_KIRIM) -> hasil.
 *
 * CATATAN PENTING (C-1, Task 3 fix round 1): WebView.evaluateJavascript
 * TIDAK menunggu (await) Promise. SKRIP_KIRIM adalah async IIFE, jadi
 * nilai yang sampai ke onReceiveValue hanyalah serialisasi objek Promise
 * ({}), BUKAN {ok, via} hasil resolve. Karena itu hasil kirim TIDAK
 * dibaca lewat callback evaluateJavascript, melainkan mengikuti pola
 * repo Kuota.SKRIP_PROBE_SESI + ekspresiBaca(): IIFE menulis hasilnya
 * ke window.__hubKirim lewat .then/.catch, dan Java membacanya lewat
 * ekspresi sinkron EKSPRESI_BACA_KIRIM (poll tiap 250 ms) sampai ada
 * hasil atau batas waktu 60 detik. Sebelum tiap kirim,
 * window.__hubKirim di-reset agar tidak terbaca hasil kirim sebelumnya.
 *
 * Perilaku di-port dari lib/room-send.js (desktop) + bedah §3.4 sebagai
 * spesifikasi perilaku — ditulis sendiri untuk aplikasi ini, BUKAN salinan
 * kode Musenatix:
 * - Composer dicari berurutan: textarea[aria-label="Message"], lalu
 *   textarea ber-aria-label "Message", lalu textarea pertama, lalu
 *   [contenteditable="true"].
 * - Isi teks lewat native prototype setter + event input (textarea/input)
 *   atau execCommand('insertText') (contenteditable); teks dibaca balik
 *   untuk memastikan menempel sebelum dikirim.
 * - Kirim lewat tombol kirim (aria-label send / send message / kirim /
 *   kirim pesan) bila enabled, else Enter (keydown/keypress/keyup).
 * - Verifikasi (poll <= 5 detik): composer kosong DAN teks muncul di
 *   feed #hatch-chat-scroll (teks di luar composer).
 * - Detect diulang <= 34 kali (jeda 250 ms) bila composer belum siap
 *   (halaman dingin / UI belum materialisasi).
 * - Halaman login (URL login/signin/auth, input password, ATAU tombol
 *   "Log in"/"Sign in" di landing page TANPA composer) -> "login".
 *   Sinyal tombol digerakkan tanpa composer (I-1): halaman chat yang
 *   sudah login tidak bisa dinyatakan "login" oleh satu tautan. Akun sedang menjawab
 *   (tombol Stop terlihat) -> "busy".
 *   Timeout total 60 detik -> "not-sent".
 * - Callback dipanggil tepat sekali (guard boolean).
 *
 * Pemakai: Task 4 (AccountRuntime.kirimPesan + BroadcastActivity).
 * Kelas ini sendiri tidak memanggil login dan tidak menyentuh room chat.
 */
public final class KirimOtomatis {

    /** Alasan gagal — sama dengan kontrak desktop (lib/room-send.js). */
    public static final String ALASAN_LOGIN = "login";
    public static final String ALASAN_NO_COMPOSER = "no-composer";
    public static final String ALASAN_BUSY = "busy";
    public static final String ALASAN_NOT_SENT = "not-sent";

    /** Ulang detect bila composer belum siap (bedah §3.4: s.d. 34 kali). */
    public static final int MAX_DETECT = 34;
    public static final long JEDA_DETECT_MS = 250L;
    /** Timeout total satu kirim, dari pemanggilan sampai callback. */
    public static final long TIMEOUT_TOTAL_MS = 60_000L;
    /** Jendela verify di dalam SKRIP_KIRIM: 20 x 250 ms = 5 detik. */
    public static final int VERIFY_POLL = 20;

    /** Hasil kirim: ok=true -> via "button"|"enter", reason null;
     *  ok=false -> via null, reason salah satu ALASAN_*. */
    public interface Callback {
        void hasil(boolean ok, String via, String alasan);
    }

    // ---------- probe detect (composer + login + sibuk) ----------

    /**
     * Mengembalikan {hasComposer, composerVisible, hasFeed, login,
     * stopPresent, url}. login=true bila URL halaman login/signin/auth,
     * ada input password, ATAU ada tombol/tautan "Log in"/"Sign in"
     * TANPA composer di halaman. Sinyal tombol itu digerakkan tanpa
     * composer (I-1, fix Task 4): halaman chat yang sudah login bisa
     * saja memuat satu tautan "Log in" (menu akun/footer), dan tanpa
     * gerbang ini tautan itu memberi login palsu sebelum composer
     * sempat diperiksa di detect(). Landing page tanpa login tidak
     * punya composer, jadi sinyal ini tetap bekerja di sana.
     * Sinyal ketiga itu perlu: landing page muse.ai saat belum login
     * (URL biasa https://muse.ai/, tanpa input password) menampilkan
     * tombol "Log in" — tanpa sinyal ini probe melaporkan
     * `no-composer`, bukan `login` (temuan live Task 4, 7 Des 2026).
     * stopPresent=true bila tombol Stop (akun sedang menjawab) terlihat.
     */
    public static final String SKRIP_PROBE =
            "(function(){try{"
                    + "var url=location.href||'';"
                    + "var lu=url.toLowerCase();"
                    + "var loginUrl=lu.indexOf('login')>=0||lu.indexOf('signin')>=0"
                    + "||lu.indexOf('sign-in')>=0||lu.indexOf('/auth')>=0;"
                    + "var loginInput=!!document.querySelector('input[type=\"password\"]');"
                    + "function findComposer(){"
                    + "var c=document.querySelector('textarea[aria-label=\"Message\"]');"
                    + "if(c)return c;"
                    + "var tas=document.querySelectorAll('textarea');"
                    + "for(var i=0;i<tas.length;i++){"
                    + "if((tas[i].getAttribute('aria-label')||'')==='Message')return tas[i];}"
                    + "if(tas.length)return tas[0];"
                    + "return document.querySelector('[contenteditable=\"true\"]');}"
                    + "var c=findComposer();"
                    + "var visible=!!(c&&(c.offsetParent||c.getClientRects().length));"
                    + "var stop=false;"
                    + "var loginBtn=false;"
                    + "var btns=document.querySelectorAll('button,[role=\"button\"],a');"
                    + "for(var j=0;j<btns.length;j++){"
                    + "var l=(btns[j].getAttribute('aria-label')||'').trim().toLowerCase();"
                    + "var t=(btns[j].innerText||'').trim().toLowerCase();"
                    + "if(l==='stop'||t==='stop'){stop=true;}"
                    + "if(l==='log in'||l==='sign in'||t==='log in'||t==='sign in')"
                    + "{loginBtn=true;}}"
                    + "return {hasComposer:!!c,composerVisible:visible,"
                    + "hasFeed:!!document.getElementById('hatch-chat-scroll'),"
                    + "login:(loginUrl||loginInput||(loginBtn&&!c)),stopPresent:stop,url:url};"
                    + "}catch(e){return {hasComposer:false,composerVisible:false,"
                    + "hasFeed:false,login:false,stopPresent:false,url:''};}})()";

    // ---------- skrip kirim: insert -> send -> verify ----------

    /**
     * Skrip kirim utuh (async IIFE, port buildSendScript desktop).
     * Placeholder __TEKS_KIRIM__ diganti skripKirim() dengan literal JSON
     * yang aman. Hasil resolve ditulis ke window.__hubKirim sebagai
     * JSON string ({ok:true, via:"button"|"enter"} atau
     * {ok:false, reason:"no-composer"|"not-sent"}); bila IIFE melempar,
     * .catch menulis {ok:false, reason:"not-sent"}.
     *
     * Hasil TIDAK PERNAH dibaca lewat onReceiveValue evaluateJavascript
     * (API itu tidak menunggu Promise — yang diterima hanya {}).
     * Java membacanya lewat EKSPRESI_BACA_KIRIM (poll sinkron).
     *
     * Urutan di dalam skrip: insert (setter native + event input, lalu
     * baca balik teks menempel) -> send (klik tombol kirim bila enabled,
     * else Enter; satu re-click bila teks masih duduk) -> verify (poll
     * <= 5 detik: composer kosong DAN teks muncul di feed
     * #hatch-chat-scroll).
     */
    public static final String SKRIP_KIRIM =
            "(async function(){"
                    + "var TEXT=__TEKS_KIRIM__;"
                    + "function sleep(ms){return new Promise(function(r){setTimeout(r,ms);});}"
                    + "function findComposer(){"
                    + "var c=document.querySelector('textarea[aria-label=\"Message\"]');"
                    + "if(c)return c;"
                    + "var tas=document.querySelectorAll('textarea');"
                    + "for(var i=0;i<tas.length;i++){"
                    + "if((tas[i].getAttribute('aria-label')||'')==='Message')return tas[i];}"
                    + "if(tas.length)return tas[0];"
                    + "return document.querySelector('[contenteditable=\"true\"]');}"
                    + "function composerText(c){"
                    + "if(!c)return null;"
                    + "if(c.tagName==='TEXTAREA'||c.tagName==='INPUT')return c.value;"
                    + "return c.innerText||'';}"
                    + "function findSendButton(){"
                    + "var btns=document.querySelectorAll('button,[role=\"button\"]');"
                    + "for(var i=0;i<btns.length;i++){"
                    + "var l=(btns[i].getAttribute('aria-label')||'').trim().toLowerCase();"
                    + "if(l==='send'||l==='send message'||l==='kirim'||l==='kirim pesan')"
                    + "return btns[i];}"
                    + "return null;}"
                    + "function buttonEnabled(b){"
                    + "return !!b&&!b.disabled&&b.getAttribute('aria-disabled')!=='true';}"
                    + "function feedText(){"
                    + "var f=document.getElementById('hatch-chat-scroll');"
                    + "return f?(f.innerText||''):null;}"
                    + "var c=findComposer();"
                    + "if(!c)return {ok:false,reason:'no-composer'};"
                    + "c.focus();"
                    + "if(c.tagName==='TEXTAREA'||c.tagName==='INPUT'){"
                    + "var proto=c.tagName==='TEXTAREA'"
                    + "?window.HTMLTextAreaElement.prototype"
                    + ":window.HTMLInputElement.prototype;"
                    + "var desc=Object.getOwnPropertyDescriptor(proto,'value');"
                    + "if(desc&&desc.set)desc.set.call(c,TEXT);else c.value=TEXT;"
                    + "}else{"
                    + "document.execCommand('selectAll',false,null);"
                    + "document.execCommand('insertText',false,TEXT);}"
                    + "c.dispatchEvent(new InputEvent('input',"
                    + "{bubbles:true,inputType:'insertText',data:TEXT}));"
                    + "if(composerText(c)!==TEXT)return {ok:false,reason:'not-sent'};"
                    + "var btn=null;"
                    + "for(var i=0;i<24;i++){"
                    + "await sleep(250);btn=findSendButton();"
                    + "if(buttonEnabled(btn))break;btn=null;}"
                    + "var via=null;"
                    + "if(btn){btn.click();via='button';}"
                    + "else{var opts={key:'Enter',code:'Enter',keyCode:13,which:13,"
                    + "bubbles:true,cancelable:true};"
                    + "c.dispatchEvent(new KeyboardEvent('keydown',opts));"
                    + "c.dispatchEvent(new KeyboardEvent('keypress',opts));"
                    + "c.dispatchEvent(new KeyboardEvent('keyup',opts));"
                    + "via='enter';}"
                    + "var reclicked=false;"
                    + "for(var j=0;j<20;j++){"
                    + "await sleep(250);"
                    + "var now=composerText(findComposer());"
                    + "var feed=feedText();"
                    + "if((now===null||now==='')&&feed!==null&&feed.indexOf(TEXT)>=0)"
                    + "return {ok:true,via:via};"
                    + "if(!reclicked&&j===9){reclicked=true;"
                    + "var b2=findSendButton();"
                    + "if(buttonEnabled(b2)){b2.click();via='button';}}}"
                    + "return {ok:false,reason:'not-sent'};"
                    + "})().then(function(r){window.__hubKirim=JSON.stringify(r);})"
                    + ".catch(function(e){"
                    + "window.__hubKirim=JSON.stringify({ok:false,reason:'not-sent'});});";

    /** Variabel halaman tempat SKRIP_KIRIM menulis hasil (pola
     *  Kuota.window.__hubSesi). */
    public static final String VAR_HASIL_KIRIM = "__hubKirim";

    /** Reset hasil kirim sebelumnya — dievaluasi SEBELUM tiap kirim
     *  agar poll baca tidak menangkap hasil kirim sebelumnya. */
    public static final String SKRIP_RESET_KIRIM = "window.__hubKirim='';";

    /** Ekspresi baca sinkron hasil kirim (pola Kuota.ekspresiBaca()):
     *  '' = belum ada hasil, selain itu JSON string {ok, via|reason}.
     *  Sinkron — tidak ada async/Promise di sini. */
    public static final String EKSPRESI_BACA_KIRIM =
            "(function(){var o=window.__hubKirim;return o||'';})()";

    /** Jeda poll baca hasil kirim (sama dengan jeda detect). */
    public static final long JEDA_BACA_KIRIM_MS = 250L;

    /** Bentuk skrip kirim untuk satu teks (literal JSON aman). */
    public static String skripKirim(String teks) {
        String t = teks == null ? "" : teks;
        return SKRIP_KIRIM.replace("__TEKS_KIRIM__", JSONObject.quote(t));
    }

    private KirimOtomatis() {
    }

    /**
     * Kirim satu pesan lewat WebView slot. Panggil dari thread utama.
     * Callback tepat sekali: ok + via, atau gagal + alasan.
     */
    public static void kirim(WebView webView, String teks, Callback cb) {
        if (cb == null) return;
        if (webView == null || teks == null || teks.isEmpty()) {
            cb.hasil(false, null, ALASAN_NOT_SENT);
            return;
        }
        new Pelaksana(webView, teks, cb).mulai();
    }

    /** Satu sesi kirim: detect berulang, lalu SKRIP_KIRIM, lalu callback. */
    private static final class Pelaksana {
        private final WebView wv;
        private final String teks;
        private final Callback cb;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private boolean selesai = false;
        private boolean pernahLihatComposer = false;

        private final Runnable batasWaktu = new Runnable() {
            @Override
            public void run() {
                akhiri(false, null, ALASAN_NOT_SENT);
            }
        };

        Pelaksana(WebView wv, String teks, Callback cb) {
            this.wv = wv;
            this.teks = teks;
            this.cb = cb;
        }

        void mulai() {
            handler.postDelayed(batasWaktu, TIMEOUT_TOTAL_MS);
            detect(0);
        }

        /** Callback sekali saja; cabut batas waktu. */
        private void akhiri(boolean ok, String via, String alasan) {
            if (selesai) return;
            selesai = true;
            handler.removeCallbacks(batasWaktu);
            cb.hasil(ok, via, alasan);
        }

        private void detect(final int percobaan) {
            if (selesai) return;
            if (percobaan >= MAX_DETECT) {
                akhiri(false, null, pernahLihatComposer
                        ? ALASAN_NOT_SENT : ALASAN_NO_COMPOSER);
                return;
            }
            wv.evaluateJavascript(SKRIP_PROBE, new ValueCallback<String>() {
                @Override
                public void onReceiveValue(String nilai) {
                    if (selesai) return;
                    JSONObject o = uraiObjek(nilai);
                    if (o == null) {
                        // WebView belum menjawab — coba lagi.
                        tundaDetect(percobaan + 1);
                        return;
                    }
                    if (o.optBoolean("login", false)) {
                        akhiri(false, null, ALASAN_LOGIN);
                        return;
                    }
                    if (o.optBoolean("stopPresent", false)) {
                        akhiri(false, null, ALASAN_BUSY);
                        return;
                    }
                    boolean ada = o.optBoolean("hasComposer", false);
                    if (ada) pernahLihatComposer = true;
                    boolean siap = ada
                            && o.optBoolean("composerVisible", false)
                            && o.optBoolean("hasFeed", false);
                    if (siap) {
                        jalankanKirim();
                        return;
                    }
                    tundaDetect(percobaan + 1);
                }
            });
        }

        private void tundaDetect(final int berikut) {
            if (selesai) return;
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    detect(berikut);
                }
            }, JEDA_DETECT_MS);
        }

        /**
         * Jalankan SKRIP_KIRIM, lalu baca hasilnya lewat poll.
         * evaluateJavascript TIDAK menunggu Promise, jadi skrip
         * dievaluasi tanpa callback hasil (null) — hasilnya ditulis
         * skrip sendiri ke window.__hubKirim dan dibaca oleh
         * bacaHasilKirim(). Sebelum itu, window.__hubKirim di-reset
         * agar poll tidak menangkap hasil kirim sebelumnya.
         */
        private void jalankanKirim() {
            if (selesai) return;
            wv.evaluateJavascript(SKRIP_RESET_KIRIM, null);
            wv.evaluateJavascript(skripKirim(teks), null);
            bacaHasilKirim();
        }

        /** Poll EKSPRESI_BACA_KIRIM tiap JEDA_BACA_KIRIM_MS sampai
         *  window.__hubKirim berisi hasil, atau batasWaktu 60 detik
         *  memanggil akhiri(not-sent). Hasil kosong ('') = belum siap,
         *  poll lagi; guard selesai menghentikan poll yang tertunda. */
        private void bacaHasilKirim() {
            if (selesai) return;
            wv.evaluateJavascript(EKSPRESI_BACA_KIRIM, new ValueCallback<String>() {
                @Override
                public void onReceiveValue(String nilai) {
                    if (selesai) return;
                    JSONObject o = uraiObjek(nilai);
                    if (o == null) {
                        // Belum ada hasil — poll lagi.
                        handler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                bacaHasilKirim();
                            }
                        }, JEDA_BACA_KIRIM_MS);
                        return;
                    }
                    if (o.optBoolean("ok", false)) {
                        akhiri(true, o.optString("via", "button"), null);
                        return;
                    }
                    String reason = o.optString("reason", ALASAN_NOT_SENT);
                    akhiri(false, null, ALASAN_NO_COMPOSER.equals(reason)
                            ? ALASAN_NO_COMPOSER : ALASAN_NOT_SENT);
                }
            });
        }

        /** Kupas pembungkus JSON hasil evaluateJavascript (pola
         *  AccountRuntime.uraiJs): '"ya"' -> ya, objek JSON -> JSONObject,
         *  'null'/kosong/gagal parse -> null. */
        private static JSONObject uraiObjek(String v) {
            if (v == null) return null;
            v = v.trim();
            if (v.isEmpty() || v.equals("null")) return null;
            if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) {
                try {
                    v = new JSONObject("{\"v\":" + v + "}").optString("v", "");
                } catch (Throwable ignored) {
                    return null;
                }
            }
            try {
                return new JSONObject(v);
            } catch (Throwable ignored) {
                return null;
            }
        }
    }
}
