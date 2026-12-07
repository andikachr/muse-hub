package id.gegevision.musehub;

import org.json.JSONObject;

/**
 * Kuota token muse.ai per akun — mekanisme meniru jalur Android yang
 * terbukti di repo gustitriprayoga/muse-multi (MEKANISME-STATISTIK.md
 * seksi D; kode di sini ditulis sendiri, bukan salinan):
 *
 * Skrip pengamat disuntik ke halaman muse.ai yang sedang login di
 * WebView akun. Skrip menyelesaikan ID Server Action
 * `fetchSubscriptionAction` dari chunk JS halaman itu sendiri, lalu
 * memanggil aksinya memakai sesi halaman (fetch POST '/' dengan header
 * Next-Action). Respons RSC diparse DI DALAM halaman menjadi model
 * kecil di bawah ini, lalu dikirim ke native lewat JavascriptInterface
 * "HubBridge". Fallback bila aksi gagal: pindai DOM panel Usage
 * (Settings → General) + MutationObserver.
 *
 * Modelnya model repo D (ditoleransi, bukan all-or-nothing): null hanya
 * bila kedua persen kosong. Sisa absolut Additional yang tampil selalu
 * teks label server; angka mentah topup hanya dipakai sebagai FALLBACK
 * persen (rasio tanpa satuan), tidak pernah ditampilkan sebagai angka.
 */
public final class Kuota {

    /** Hash aksi cadangan — sama dengan bawaan desktop kita dan repo D
     *  (dua basis kode independen, hash sama). Artefak build frontend
     *  muse.ai; resolusi utama tetap dari chunk halaman. */
    public static final String HASH_BAWAAN = "406cd44441421b58cea8309747129141947de9f499";

    /** Ambang peringatan bar Weekly (aturan desktop lib/sidebar-token). */
    public static final int AMBANG_WARN = 80;

    public static final class Model {
        public String planName = "";
        public Integer weeklyUsedPercent;      // null = tidak terbaca
        public String weeklyResetText = "";    // tanggal saja, mis. "Dec 12"
        public Integer additionalUsedPercent;  // null = tidak terbaca
        public String additionalLeftText = ""; // sisa absolut versi label server
        public boolean additionalPermanent;
        public long fetchedAt;
        public boolean stale;

        public boolean peringatan() {
            return weeklyUsedPercent != null && weeklyUsedPercent >= AMBANG_WARN;
        }

        public JSONObject keJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("planName", planName);
                if (weeklyUsedPercent != null) o.put("weeklyUsedPercent", weeklyUsedPercent);
                o.put("weeklyResetText", weeklyResetText);
                if (additionalUsedPercent != null) {
                    o.put("additionalUsedPercent", additionalUsedPercent);
                }
                o.put("additionalLeftText", additionalLeftText);
                o.put("additionalPermanent", additionalPermanent);
                o.put("fetchedAt", fetchedAt);
                o.put("stale", stale);
            } catch (Throwable ignored) {
            }
            return o;
        }

        public static Model dariJson(JSONObject o) {
            if (o == null) return null;
            Model m = new Model();
            m.planName = o.optString("planName", "");
            m.weeklyUsedPercent = persenDari(o, "weeklyUsedPercent");
            m.weeklyResetText = o.optString("weeklyResetText", "");
            m.additionalUsedPercent = persenDari(o, "additionalUsedPercent");
            m.additionalLeftText = o.optString("additionalLeftText", "");
            m.additionalPermanent = o.optBoolean("additionalPermanent", false);
            m.fetchedAt = o.optLong("fetchedAt", 0);
            m.stale = o.optBoolean("stale", false);
            if (m.weeklyUsedPercent == null && m.additionalUsedPercent == null) return null;
            return m;
        }

        /**
         * Parse payload JSON yang dikirim skrip pengamat lewat bridge.
         * Native memvalidasi ulang: persen dijepit 0..100, teks dipotong
         * wajar, dan payload tanpa satu pun persen ditolak.
         */
        public static Model dariPayloadBridge(String json) {
            if (json == null || json.isEmpty()) return null;
            try {
                JSONObject o = new JSONObject(json);
                Model m = new Model();
                m.planName = potong(o.optString("planName", "").trim(), 60);
                m.weeklyUsedPercent = persenDari(o, "weeklyUsedPercent");
                m.weeklyResetText = potong(o.optString("weeklyResetText", "").trim(), 60);
                m.additionalUsedPercent = persenDari(o, "additionalUsedPercent");
                m.additionalLeftText = potong(o.optString("additionalLeftText", "").trim(), 80);
                m.additionalPermanent = o.optBoolean("additionalPermanent", false);
                if (m.weeklyUsedPercent == null && m.additionalUsedPercent == null) {
                    return null;
                }
                return m;
            } catch (Throwable t) {
                return null;
            }
        }

        private static Integer persenDari(JSONObject o, String kunci) {
            if (!o.has(kunci) || o.isNull(kunci)) return null;
            double d = o.optDouble(kunci, Double.NaN);
            if (!Double.isFinite(d)) return null;
            int v = (int) Math.round(d);
            if (v < 0) v = 0;
            if (v > 100) v = 100;
            return v;
        }

        private static String potong(String s, int maks) {
            return s.length() <= maks ? s : s.substring(0, maks);
        }
    }

    private Kuota() {
    }

    // ---------- probe login (pola referensi A.2 + desktop B.1) ----------

    /**
     * Probe DOM login: halaman login muse.ai punya kolom kata sandi dan
     * TIDAK punya kolom ketik chat. Hasil 'ya' / 'tidak' / 'takjelas' —
     * 'takjelas' berarti halaman tidak membuktikan apa pun.
     */
    public static final String SKRIP_PROBE_LOGIN =
            "(function(){try{"
                    + "if(document.querySelector('input[type=\"password\"]'))return 'tidak';"
                    + "var sels=['textarea','[contenteditable=\"true\"]','[role=\"textbox\"]'];"
                    + "for(var i=0;i<sels.length;i++){"
                    + "if(document.querySelector(sels[i]))return 'ya';}"
                    + "return 'takjelas';"
                    + "}catch(e){return 'takjelas';}})()";

    /**
     * Probe sesi langsung (pola D.5 repo gusti, dijalankan sebagai
     * probe aktif, bukan hook fetch): fetch /api/session dari konteks
     * halaman — hasilnya disimpan di window.__hubSesi dan dibaca dengan
     * ekspresiBaca("__hubSesi"). HTTP 200 = login, 401 = belum login.
     */
    public static final String SKRIP_PROBE_SESI =
            "(function(){"
                    + "window.__hubSesi={s:'run'};"
                    + "fetch('/api/session',{credentials:'include'})"
                    + ".then(function(r){window.__hubSesi={s:'ok',http:r.status};})"
                    + ".catch(function(e){window.__hubSesi={s:'err'};});"
                    + "return 'run';})()";

    /** Ekspresi baca hasil skrip asinkron: '' = belum mulai,
     *  'run' = masih jalan, selain itu JSON.stringify hasilnya. */
    public static String ekspresiBaca(String namaVar) {
        return "(function(){var o=window." + namaVar + ";"
                + "if(!o)return '';"
                + "if(o.s==='run')return 'run';"
                + "return JSON.stringify(o);})()";
    }

    // ---------- skrip pengamat kuota (disuntik ke halaman muse.ai) ----------

    /**
     * Skrip pengamat — mekanisme D.1–D.4, ditulis untuk aplikasi ini.
     * Idempoten per dokumen (bendera window.__hubPengamat). Memasang
     * window.__hubSyncKuota() untuk pemicu dari native, sinkron awal
     * ±1,4 dtk sesudah terpasang, dan pengamat DOM (MutationObserver)
     * sebagai fallback penangkap panel Usage. Melapor HANYA lewat
     * HubBridge.onKuota(json) dan hanya dari hostname muse.ai.
     * Tangkapan mentah probe (teks RSC sumber 'aksi', atau teks panel
     * Usage sumber 'dom', dipotong 24000 karakter) disimpan di
     * window.__hubTangkapanTerakhir dan dilampirkan kirim() ke model
     * sebagai `tangkapan` — native menulisnya ke
     * diagnostik/slot&lt;N&gt;.json (Task 10) tanpa mengubah bentuk model.
     */
    public static final String SKRIP_PENGAMAT =
            "(function(){"
            + "if(!location.hostname||location.hostname.indexOf('muse.ai')===-1)return;"
            + "if(window.__hubPengamat)return;"
            + "window.__hubPengamat=true;"
            + "var HASH_CADANGAN='" + HASH_BAWAAN + "';"
            + "function parseSub(sub){"
            + "if(!sub||typeof sub!=='object')return null;"
            + "var usage=sub.usage||{};"
            + "var weekly=null;"
            + "if(typeof usage.percentUsed==='number')weekly=Math.round(usage.percentUsed);"
            + "if(weekly===null&&typeof sub.usageRowValueLabel==='string'){"
            + "var wm=sub.usageRowValueLabel.match(/(\\d{1,3})\\s*%/);"
            + "if(wm)weekly=parseInt(wm[1],10);}"
            + "var reset='';"
            + "if(typeof sub.statusSubtitle==='string'&&sub.statusSubtitle.trim()){"
            + "reset=sub.statusSubtitle"
            + ".replace(/^weekly\\s+limit\\s+resets?(?:\\s+on)?\\s+/i,'')"
            + ".replace(/^resets?(?:\\s+on)?\\s+/i,'').trim();"
            + "}else if(typeof usage.resetsAt==='number'&&usage.resetsAt>0){"
            + "try{reset=new Date(usage.resetsAt*1000)"
            + ".toLocaleDateString('en-US',{month:'short',day:'numeric'});}catch(e){}}"
            + "var plan='';"
            + "if(typeof sub.usageRowLabel==='string'&&sub.usageRowLabel.trim())"
            + "plan=sub.usageRowLabel.trim();"
            + "else if(sub.tier&&typeof sub.tier.name==='string')plan=sub.tier.name.trim();"
            + "var addPct=null,addLeft='';"
            + "if(typeof sub.topupRowValueLabel==='string'&&sub.topupRowValueLabel.trim()){"
            + "var am=sub.topupRowValueLabel.match(/(\\d{1,3})\\s*%\\s*used(?:\\s*\\(([^)]+)\\))?/i);"
            + "if(am){addPct=parseInt(am[1],10);if(am[2])addLeft=am[2].trim();}"
            + "else addLeft=sub.topupRowValueLabel.trim();}"
            + "if(addPct===null&&typeof sub.topupTotal==='number'&&sub.topupTotal>0"
            + "&&typeof sub.topupBalance==='number'){"
            + "addPct=Math.max(0,Math.min(100,"
            + "Math.round((1-(sub.topupBalance/sub.topupTotal))*100)));}"
            + "var perm=!!((typeof sub.topupTotal==='number'&&sub.topupTotal>0)"
            + "||(typeof sub.topupBalance==='number'&&sub.topupBalance>0)"
            + "||(typeof sub.topupRowLabel==='string'&&sub.topupRowLabel.trim()));"
            + "if(weekly===null&&addPct===null)return null;"
            + "return {planName:plan,weeklyUsedPercent:weekly,weeklyResetText:reset,"
            + "additionalUsedPercent:addPct,additionalLeftText:addLeft,"
            + "additionalPermanent:perm};}"
            + "function parseRsc(text){"
            + "if(!text||text.indexOf('\"subscription\"')===-1)return null;"
            + "var lines=text.split(/\\r?\\n/);"
            + "for(var i=0;i<lines.length;i++){"
            + "var line=lines[i].trim();var ci=line.indexOf(':');"
            + "var jp=(ci>0&&ci<=4)?line.slice(ci+1):line;"
            + "if(jp.charAt(0)!=='{')continue;"
            + "try{var p=JSON.parse(jp);"
            + "if(p&&p.subscription){var m=parseSub(p.subscription);if(m)return m;}"
            + "}catch(e){}}"
            + "return null;}"
            + "function kirim(model){"
            + "if(!model)return false;"
            + "if(window.__hubTangkapanTerakhir)"
            + "model.tangkapan=window.__hubTangkapanTerakhir;"
            + "var kunci=JSON.stringify(model);"
            + "if(window.__hubKuotaTerakhir===kunci)return true;"
            + "window.__hubKuotaTerakhir=kunci;"
            + "if(window.HubBridge&&window.HubBridge.onKuota){"
            + "window.HubBridge.onKuota(kunci);}"
            + "return true;}"
            + "function dariDom(){"
            + "var body=document.body;if(!body)return null;"
            + "var raw=body.innerText||'';"
            + "if(!raw||(raw.indexOf('% used')===-1&&raw.indexOf('Weekly limit')===-1))"
            + "return null;"
            + "var lines=raw.split(/\\r?\\n/).map(function(s){return s.trim();})"
            + ".filter(Boolean);"
            + "var ui=-1;"
            + "for(var i=0;i<lines.length;i++){if(/^usage$/i.test(lines[i])){ui=i;break;}}"
            + "var slice=ui>=0?lines.slice(ui+1,ui+24):lines;"
            + "var end=slice.length;"
            + "for(var j=0;j<slice.length;j++){"
            + "if(/^(language|appearance|meta account|redeem invite code)$/i.test(slice[j]))"
            + "{end=j;break;}}"
            + "var block=slice.slice(0,end);var ai=-1;"
            + "for(var k=0;k<block.length;k++){"
            + "if(/additional\\s+tokens/i.test(block[k])){ai=k;break;}}"
            + "var wl=ai>=0?block.slice(0,ai):block;"
            + "var al=ai>=0?block.slice(ai):[];"
            + "var wt=wl.join('\\n'),at=al.join('\\n');"
            + "var wpm=wt.match(/(\\d{1,3})\\s*%\\s*used/i);"
            + "var wrm=wt.match(/weekly\\s+limit\\s+resets?(?:\\s+on)?\\s+([^\\n]+)/i);"
            + "var plan='';"
            + "for(var p=0;p<wl.length;p++){var ln=wl[p];"
            + "if(/%|\\bweekly\\b|\\bupgrade\\b|\\bnever expires\\b/i.test(ln))continue;"
            + "if(ln.length>=2&&ln.length<=36){plan=ln;break;}}"
            + "var apm=at.match(/(\\d{1,3})\\s*%\\s*used(?:\\s*\\(([^)]+)\\))?/i);"
            + "var alm=at.match(/\\(([^)]*(?:left|tokens)[^)]*)\\)/i);"
            + "var wp=wpm?parseInt(wpm[1],10):null;"
            + "var ap=apm?parseInt(apm[1],10):null;"
            + "if(wp===null&&ap===null)return null;"
            + "window.__hubTangkapanTerakhir="
            + "{sumber:'dom',teks:raw.slice(0,24000)};"
            + "return {planName:plan,weeklyUsedPercent:wp,"
            + "weeklyResetText:wrm?wrm[1].trim():'',"
            + "additionalUsedPercent:ap,"
            + "additionalLeftText:(apm&&apm[2])?apm[2].trim():(alm?alm[1].trim():''),"
            + "additionalPermanent:/never\\s+expires/i.test(at)};}"
            + "function resolusiAksi(){"
            + "if(window.__hubAksiId)return Promise.resolve(window.__hubAksiId);"
            + "var skrip=document.querySelectorAll('script[src*=\"/_next/static/\"]');"
            + "var rantai=Promise.resolve(null);"
            + "skrip.forEach(function(el){"
            + "rantai=rantai.then(function(ketemu){"
            + "if(ketemu)return ketemu;"
            + "return fetch(el.src,{cache:'force-cache'})"
            + ".then(function(r){return r.text();})"
            + ".then(function(txt){"
            + "var m=txt.match(/[\"']([0-9a-f]{40,42})[\"'][^;\\n]{0,120}"
            + "\"fetchSubscriptionAction\"/);"
            + "return (m&&m[1])?m[1]:null;})"
            + ".catch(function(){return null;});});});"
            + "return rantai.then(function(id){"
            + "window.__hubAksiId=id||HASH_CADANGAN;"
            + "return window.__hubAksiId;});}"
            + "window.__hubSyncKuota=function(){"
            + "if(window.__hubSedangAmbil)return;"
            + "window.__hubSedangAmbil=true;"
            + "resolusiAksi().then(function(id){"
            + "return fetch('/',{method:'POST',credentials:'include',"
            + "headers:{'Accept':'text/x-component',"
            + "'Content-Type':'text/plain;charset=UTF-8','Next-Action':id},"
            + "body:JSON.stringify([{includeAgreement:false}])});})"
            + ".then(function(r){return r&&r.ok?r.text():null;})"
            + ".then(function(txt){"
            + "var m=txt?parseRsc(txt):null;"
            + "if(m){window.__hubTangkapanTerakhir="
            + "{sumber:'aksi',teks:txt.slice(0,24000)};kirim(m);}"
            + "else kirim(dariDom());})"
            + ".catch(function(){kirim(dariDom());})"
            + ".then(function(){window.__hubSedangAmbil=false;});};"
            + "var timerDom=null;"
            + "var obs=new MutationObserver(function(){"
            + "if(timerDom)clearTimeout(timerDom);"
            + "timerDom=setTimeout(function(){kirim(dariDom());},500);});"
            + "if(document.body)obs.observe(document.body,"
            + "{childList:true,subtree:true,characterData:true});"
            + "setTimeout(function(){window.__hubSyncKuota();},1400);"
            + "})()";
}
