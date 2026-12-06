package id.gegevision.musehub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Layar Ruang Obrolan (v1.4.0, Fase 2) — proses utama. Satu ruang, satu
 * linimasa lokal di perangkat (RuangObrolan): pengguna menulis SEBAGAI
 * akun terpilih; @mention di teks (atau bel manual lewat tekan-lama)
 * membuat bel ke jendela akun target — semantik relay + batas 3 ronde
 * persis desktop (lib/room-chat.js). Tampilan mengikuti halaman ruang
 * desktop: strip anggota .mchip (avatar mini + nama + titik status
 * hidup), gelembung .rmsg (panel radius 16, garis aksen warna akun di
 * kiri, kepala nama berwarna + pil relay "Relay · Pengirim → Target ·
 * Ronde n", jam di kanan), composer pil radius 22.
 *
 * Umpan disegarkan dengan polling sidik berkas ±2 detik selama layar
 * tampak — pesan yang ditulis proses akun (catatan bel) ikut muncul.
 */
public class RuangActivity extends Activity {

    public static final String EXTRA_PENGIRIM_SLOT = "ruang_pengirim_slot";
    public static final String EXTRA_BALAS_BEL = "ruang_balas_bel";
    public static final String EXTRA_BALAS_RONDE = "ruang_balas_ronde";
    public static final String EXTRA_BALAS_RANTAI = "ruang_balas_rantai";
    public static final String EXTRA_BALAS_PESAN = "ruang_balas_pesan";
    public static final String EXTRA_BALAS_DARI = "ruang_balas_dari";

    private Roster roster;
    private int pengirimSlot = -1;

    // Konteks balasan atas bel (null = pesan segar, ronde 0).
    private boolean adaKonteks = false;
    private int konteksRonde = 0;
    private String konteksRantai = null;
    private String konteksPesan = null;
    private String konteksDari = "";

    private LinearLayout kolomStrip;
    private LinearLayout kolomUmpan;
    private ScrollView gulirUmpan;
    private LinearLayout barisPengirim;
    private LinearLayout barisKonteks;
    private TextView teksKonteks;
    private EditText masukan;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private String sidikTerakhir = "";
    private String modeAwal = "";
    private final Runnable jajakUmpan = new Runnable() {
        @Override
        public void run() {
            // Tema/bahasa bisa berubah saat ruang terbuka (preferensi
            // dibaca ulang berkala) — bangun ulang tampilan bila berubah.
            Tema.muat(RuangActivity.this);
            if (!Tema.tandaMode().equals(modeAwal)) {
                recreate();
                return;
            }
            String s = RuangObrolan.sidikUmpan(RuangActivity.this);
            if (!s.equals(sidikTerakhir)) {
                sidikTerakhir = s;
                gambarUmpan();
                gambarStrip();
            }
            handler.postDelayed(this, 2000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Tema.muat(this);
        modeAwal = Tema.tandaMode();
        Tema.aturBar(this, Tema.PANEL);

        roster = Roster.muat(this);

        Intent masuk = getIntent();
        if (masuk != null) {
            int ps = masuk.getIntExtra(EXTRA_PENGIRIM_SLOT, -1);
            if (ps > 0 && roster.cari(ps) != null) pengirimSlot = ps;
            String bel = masuk.getStringExtra(EXTRA_BALAS_BEL);
            if (bel != null) {
                adaKonteks = true;
                konteksRonde = masuk.getIntExtra(EXTRA_BALAS_RONDE, 0);
                konteksRantai = masuk.getStringExtra(EXTRA_BALAS_RANTAI);
                konteksPesan = masuk.getStringExtra(EXTRA_BALAS_PESAN);
                konteksDari = masuk.getStringExtra(EXTRA_BALAS_DARI);
                if (konteksDari == null) konteksDari = "";
            }
        }
        if (pengirimSlot < 0 && !roster.daftar.isEmpty()) {
            pengirimSlot = roster.daftar.get(0).slot;
        }

        bangunTampilan();
        sidikTerakhir = RuangObrolan.sidikUmpan(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Tema.muat(this);
        if (!Tema.tandaMode().equals(modeAwal)) {
            recreate();
            return;
        }
        roster = Roster.muat(this);
        if (pengirimSlot < 0 && !roster.daftar.isEmpty()) {
            pengirimSlot = roster.daftar.get(0).slot;
        }
        gambarStrip();
        gambarPengirim();
        gambarKonteks();
        gambarUmpan();
        sidikTerakhir = RuangObrolan.sidikUmpan(this);
        handler.removeCallbacks(jajakUmpan);
        handler.postDelayed(jajakUmpan, 2000L);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(jajakUmpan);
        super.onPause();
    }

    // ================= tampilan =================

    private void bangunTampilan() {
        LinearLayout akar = new LinearLayout(this);
        akar.setOrientation(LinearLayout.VERTICAL);
        akar.setBackgroundColor(Tema.BG);

        // Kepala ruang (.roomhead): tombol kembali, judul + sub anggota.
        LinearLayout kepala = new LinearLayout(this);
        kepala.setOrientation(LinearLayout.HORIZONTAL);
        kepala.setGravity(Gravity.CENTER_VERTICAL);
        kepala.setBackgroundColor(Tema.PANEL);
        kepala.setPadding(dp(12), dp(10), dp(16), dp(10));
        akar.addView(kepala, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView kembali = Tema.tombolKecil(this, "‹");
        kembali.setTextSize(17);
        kembali.setPadding(dp(9), dp(2), dp(9), dp(4));
        kembali.setOnClickListener(v -> finish());
        kepala.addView(kembali, new LinearLayout.LayoutParams(dp(34), dp(30)));

        LinearLayout judulBlok = new LinearLayout(this);
        judulBlok.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lpJudul = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpJudul.leftMargin = dp(10);
        kepala.addView(judulBlok, lpJudul);

        TextView judul = new TextView(this);
        judul.setText(Bahasa.t("ruangObrolan"));
        judul.setTextColor(Tema.TXT);
        judul.setTextSize(18);
        judul.setTypeface(judul.getTypeface(), Typeface.BOLD);
        judulBlok.addView(judul);

        TextView sub = new TextView(this);
        sub.setText(Bahasa.t("ruangSub").replace("{n}",
                String.valueOf(roster.daftar.size())));
        sub.setTextColor(Tema.MUT);
        sub.setTextSize(12.5f);
        judulBlok.addView(sub);

        View garis = new View(this);
        garis.setBackgroundColor(Tema.LINE);
        akar.addView(garis, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));

        // Strip anggota (.mchip) — satu baris bisa digeser.
        HorizontalScrollView gulirStrip = new HorizontalScrollView(this);
        gulirStrip.setHorizontalScrollBarEnabled(false);
        gulirStrip.setPadding(dp(16), dp(10), dp(16), dp(2));
        kolomStrip = new LinearLayout(this);
        kolomStrip.setOrientation(LinearLayout.HORIZONTAL);
        gulirStrip.addView(kolomStrip);
        akar.addView(gulirStrip, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Umpan.
        gulirUmpan = new ScrollView(this);
        kolomUmpan = new LinearLayout(this);
        kolomUmpan.setOrientation(LinearLayout.VERTICAL);
        kolomUmpan.setPadding(dp(16), dp(4), dp(16), dp(10));
        gulirUmpan.addView(kolomUmpan);
        akar.addView(gulirUmpan, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Baris konteks balasan bel (tersembunyi bila tidak ada).
        barisKonteks = new LinearLayout(this);
        barisKonteks.setOrientation(LinearLayout.HORIZONTAL);
        barisKonteks.setGravity(Gravity.CENTER_VERTICAL);
        barisKonteks.setPadding(dp(20), dp(6), dp(20), 0);
        teksKonteks = new TextView(this);
        teksKonteks.setTextColor(Tema.WARN_T);
        teksKonteks.setTextSize(12);
        barisKonteks.addView(teksKonteks, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView lepas = Tema.tombolKecil(this, Bahasa.t("lepas"));
        lepas.setOnClickListener(v -> {
            adaKonteks = false;
            gambarKonteks();
        });
        barisKonteks.addView(lepas);
        akar.addView(barisKonteks, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Pemilih pengirim: chip akun (menulis sebagai akun terpilih).
        HorizontalScrollView gulirPengirim = new HorizontalScrollView(this);
        gulirPengirim.setHorizontalScrollBarEnabled(false);
        gulirPengirim.setPadding(dp(16), dp(8), dp(16), 0);
        barisPengirim = new LinearLayout(this);
        barisPengirim.setOrientation(LinearLayout.HORIZONTAL);
        gulirPengirim.addView(barisPengirim);
        akar.addView(gulirPengirim, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView labelKirim = new TextView(this);
        labelKirim.setText(Bahasa.t("menulisSebagai"));
        labelKirim.setTextColor(Tema.MUT);
        labelKirim.setTextSize(11.5f);
        labelKirim.setPadding(dp(20), dp(8), 0, 0);
        // Label di atas baris chip — disisipkan sebelum strip pengirim.
        akar.removeView(gulirPengirim);
        akar.addView(labelKirim);
        akar.addView(gulirPengirim, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Composer (.roomcomposer): pil radius 22 + tombol Kirim radius 22.
        LinearLayout composer = new LinearLayout(this);
        composer.setOrientation(LinearLayout.HORIZONTAL);
        composer.setGravity(Gravity.BOTTOM);
        composer.setPadding(dp(16), dp(10), dp(16), dp(14));
        akar.addView(composer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        masukan = new EditText(this);
        masukan.setHint(Bahasa.t("petunjukPesan"));
        masukan.setTextSize(14);
        masukan.setTextColor(Tema.TXT);
        masukan.setHintTextColor(Tema.MUT);
        masukan.setBackground(latarPil());
        masukan.setPadding(dp(16), dp(11), dp(16), dp(11));
        masukan.setMaxLines(4);
        masukan.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        composer.addView(masukan, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView kirim = new TextView(this);
        kirim.setText(Bahasa.t("kirim"));
        kirim.setTextSize(14);
        kirim.setTypeface(kirim.getTypeface(), Typeface.BOLD);
        kirim.setTextColor(Color.WHITE);
        kirim.setGravity(Gravity.CENTER);
        GradientDrawable latarKirim = new GradientDrawable();
        latarKirim.setColor(Tema.ACCENT);
        latarKirim.setCornerRadius(dp(22));
        kirim.setBackground(latarKirim);
        kirim.setPadding(dp(20), dp(11), dp(20), dp(11));
        kirim.setClickable(true);
        kirim.setFocusable(true);
        kirim.setOnClickListener(v -> kirimPesan());
        LinearLayout.LayoutParams lpKirim = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpKirim.leftMargin = dp(10);
        composer.addView(kirim, lpKirim);

        setContentView(akar);
        gambarStrip();
        gambarPengirim();
        gambarKonteks();
        gambarUmpan();
    }

    private GradientDrawable latarPil() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(Tema.PANEL);
        d.setCornerRadius(dp(22));
        d.setStroke(Math.max(1, dp(1)), Tema.LINE);
        return d;
    }

    /** Strip anggota .mchip desktop: avatar mini + nama + titik status. */
    private void gambarStrip() {
        if (kolomStrip == null) return;
        kolomStrip.removeAllViews();
        long now = System.currentTimeMillis();
        boolean pertama = true;
        for (Roster.Entri e : roster.daftar) {
            StatusAkun.Laporan lap = StatusAkun.baca(this, e.slot);
            StatusAkun.Vonis vonis = StatusAkun.vonis(lap, e.pernahDibuka, now);

            LinearLayout chip = new LinearLayout(this);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable latar = new GradientDrawable();
            latar.setColor(Tema.PANEL);
            latar.setCornerRadius(dp(16));
            latar.setStroke(Math.max(1, dp(1)), Tema.LINE);
            chip.setBackground(latar);
            chip.setPadding(dp(4), dp(3), dp(11), dp(3));
            LinearLayout.LayoutParams lpChip = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (!pertama) lpChip.leftMargin = dp(7);
            pertama = false;
            kolomStrip.addView(chip, lpChip);

            PixelAvatarView ava = new PixelAvatarView(this);
            ava.setAkun(e.nama, e.warna, Slot.warnaTerangUntukWarna(e.warna));
            chip.addView(ava, new LinearLayout.LayoutParams(dp(22), dp(22)));

            TextView nama = new TextView(this);
            nama.setText(e.nama);
            nama.setTextColor(Tema.TXT);
            nama.setTextSize(12);
            nama.setTypeface(nama.getTypeface(), Typeface.BOLD);
            nama.setSingleLine(true);
            LinearLayout.LayoutParams lpNama = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpNama.leftMargin = dp(7);
            chip.addView(nama, lpNama);

            View titik = Tema.titikStatus(this, vonis.warna);
            LinearLayout.LayoutParams lpTitik = new LinearLayout.LayoutParams(dp(7), dp(7));
            lpTitik.leftMargin = dp(7);
            chip.addView(titik, lpTitik);

            TextView st = new TextView(this);
            st.setText(vonis.teks);
            st.setTextColor(Tema.MUT);
            st.setTextSize(11);
            st.setSingleLine(true);
            st.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams lpSt = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpSt.leftMargin = dp(4);
            chip.addView(st, lpSt);
        }
    }

    /** Chip pemilih pengirim di atas composer. */
    private void gambarPengirim() {
        if (barisPengirim == null) return;
        barisPengirim.removeAllViews();
        boolean pertama = true;
        for (final Roster.Entri e : roster.daftar) {
            boolean terpilih = e.slot == pengirimSlot;
            LinearLayout chip = new LinearLayout(this);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable latar = new GradientDrawable();
            latar.setColor(terpilih ? Tema.PANEL2 : Tema.PANEL);
            latar.setCornerRadius(dp(16));
            latar.setStroke(Math.max(1, dp(terpilih ? 2 : 1)),
                    terpilih ? Tema.ACCENT : Tema.LINE);
            chip.setBackground(latar);
            chip.setPadding(dp(4), dp(4), dp(12), dp(4));
            chip.setClickable(true);
            chip.setFocusable(true);
            LinearLayout.LayoutParams lpChip = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (!pertama) lpChip.leftMargin = dp(7);
            pertama = false;
            barisPengirim.addView(chip, lpChip);

            PixelAvatarView ava = new PixelAvatarView(this);
            ava.setAkun(e.nama, e.warna, Slot.warnaTerangUntukWarna(e.warna));
            chip.addView(ava, new LinearLayout.LayoutParams(dp(26), dp(26)));

            TextView nama = new TextView(this);
            nama.setText(e.nama);
            nama.setTextColor(Tema.TXT);
            nama.setTextSize(13);
            if (terpilih) nama.setTypeface(nama.getTypeface(), Typeface.BOLD);
            nama.setSingleLine(true);
            LinearLayout.LayoutParams lpNama = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpNama.leftMargin = dp(7);
            chip.addView(nama, lpNama);

            chip.setOnClickListener(v -> {
                pengirimSlot = e.slot;
                gambarPengirim();
            });
        }
    }

    private void gambarKonteks() {
        if (barisKonteks == null) return;
        barisKonteks.setVisibility(adaKonteks ? View.VISIBLE : View.GONE);
        if (adaKonteks) {
            teksKonteks.setText(Bahasa.t("konteksBel")
                    .replace("{nama}", konteksDari)
                    .replace("{n}", String.valueOf(konteksRonde)));
        }
    }

    // ================= umpan =================

    private void gambarUmpan() {
        if (kolomUmpan == null) return;
        kolomUmpan.removeAllViews();
        List<RuangObrolan.Pesan> semua = RuangObrolan.bacaSemua(this);
        if (semua.isEmpty()) {
            TextView kosong = new TextView(this);
            kosong.setText(Bahasa.t("ruangKosong"));
            kosong.setTextColor(Tema.MUT);
            kosong.setTextSize(13.5f);
            kosong.setLineSpacing(0, 1.6f);
            kosong.setGravity(Gravity.CENTER);
            kosong.setPadding(dp(24), dp(18), dp(24), 0);
            kolomUmpan.addView(kosong);
            return;
        }
        for (RuangObrolan.Pesan p : semua) {
            if (RuangObrolan.JENIS_CATATAN.equals(p.jenis)) {
                kolomUmpan.addView(barisCatatan(p));
            } else {
                kolomUmpan.addView(gelembung(p));
            }
        }
        gulirUmpan.post(() -> gulirUmpan.fullScroll(View.FOCUS_DOWN));
    }

    private View barisCatatan(RuangObrolan.Pesan p) {
        TextView t = new TextView(this);
        t.setText(p.teks);
        t.setTextColor(Tema.MUT);
        t.setTextSize(11.5f);
        t.setTypeface(t.getTypeface(), Typeface.ITALIC);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(16), dp(4), dp(16), dp(2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        t.setLayoutParams(lp);
        return t;
    }

    /** Warna aksen akun pemilik slot dari roster (fallback: palet slot). */
    private int warnaSlot(int slot) {
        Roster.Entri e = roster != null ? roster.cari(slot) : null;
        return e != null ? e.warna : Slot.warnaUntuk(Math.max(1, slot));
    }

    /** Gelembung .rmsg desktop: avatar 30 + badan panel, aksen kiri warna
     *  akun pengirim, kepala nama berwarna + pil relay, jam di kanan. */
    private View gelembung(final RuangObrolan.Pesan p) {
        int aksen = warnaSlot(Math.max(1, p.dariSlot));

        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        baris.setGravity(Gravity.BOTTOM);
        LinearLayout.LayoutParams lpBaris = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpBaris.topMargin = dp(14);
        baris.setLayoutParams(lpBaris);

        PixelAvatarView ava = new PixelAvatarView(this);
        ava.setAkun(p.dariNama, aksen, Slot.warnaTerangUntukWarna(aksen));
        baris.addView(ava, new LinearLayout.LayoutParams(dp(30), dp(30)));

        LinearLayout badan = new LinearLayout(this);
        badan.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lpBadan = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpBadan.leftMargin = dp(9);
        baris.addView(badan, lpBadan);

        // Garis aksen kiri 4dp (gelembung akun desktop).
        View strip = new View(this);
        GradientDrawable latarStrip = new GradientDrawable();
        latarStrip.setColor(aksen);
        latarStrip.setCornerRadius(dp(2));
        strip.setBackground(latarStrip);
        badan.addView(strip, new LinearLayout.LayoutParams(
                dp(4), ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable latarIsi = new GradientDrawable();
        latarIsi.setColor(Tema.PANEL);
        // radius 16, sudut kiri-bawah 5 seperti .rbody desktop.
        latarIsi.setCornerRadii(new float[]{
                dp(16), dp(16), dp(16), dp(16), dp(16), dp(16), dp(5), dp(5)});
        latarIsi.setStroke(Math.max(1, dp(1)), Tema.LINE);
        isi.setBackground(latarIsi);
        isi.setPadding(dp(13), dp(9), dp(13), dp(10));
        badan.addView(isi, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Kepala gelembung: nama berwarna + pil relay | jam.
        LinearLayout kepala = new LinearLayout(this);
        kepala.setOrientation(LinearLayout.HORIZONTAL);
        kepala.setGravity(Gravity.CENTER_VERTICAL);
        isi.addView(kepala);

        TextView nama = new TextView(this);
        nama.setText(p.dariNama);
        nama.setTextColor(aksen);
        nama.setTextSize(12.5f);
        nama.setTypeface(nama.getTypeface(), Typeface.BOLD);
        nama.setSingleLine(true);
        kepala.addView(nama, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (p.adaRelay) {
            TextView pil = new TextView(this);
            pil.setText(Bahasa.t("pilRelay")
                    .replace("{dari}", p.relayDariNama)
                    .replace("{ke}", p.dariNama)
                    .replace("{n}", String.valueOf(p.ronde)));
            pil.setTextColor(Tema.SUB);
            pil.setTextSize(10.5f);
            pil.setTypeface(pil.getTypeface(), Typeface.BOLD);
            GradientDrawable latarPil = new GradientDrawable();
            latarPil.setColor(Tema.PANEL2);
            latarPil.setCornerRadius(dp(8));
            latarPil.setStroke(Math.max(1, dp(1)), Tema.LINE);
            pil.setBackground(latarPil);
            pil.setPadding(dp(7), dp(1), dp(7), dp(1));
            pil.setSingleLine(true);
            pil.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams lpPil = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpPil.leftMargin = dp(8);
            kepala.addView(pil, lpPil);
        }

        TextView jam = new TextView(this);
        jam.setText(StatusAkun.jamSingkat(p.ts));
        jam.setTextColor(Tema.MUT);
        jam.setTextSize(11.5f);
        LinearLayout.LayoutParams lpJam = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpJam.leftMargin = dp(8);
        kepala.addView(jam, lpJam);

        TextView teks = new TextView(this);
        teks.setText(p.teks);
        teks.setTextColor(Tema.TXT);
        teks.setTextSize(14);
        teks.setLineSpacing(0, 1.55f);
        LinearLayout.LayoutParams lpTeks = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpTeks.topMargin = dp(2);
        isi.addView(teks, lpTeks);

        if (p.rantaiDitutup) {
            TextView tutup = new TextView(this);
            tutup.setText(Bahasa.t("rantaiDitutup"));
            tutup.setTextColor(Tema.MUT);
            tutup.setTextSize(11.5f);
            tutup.setTypeface(tutup.getTypeface(), Typeface.ITALIC);
            LinearLayout.LayoutParams lpTutup = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpTutup.topMargin = dp(5);
            isi.addView(tutup, lpTutup);
        }

        baris.setOnLongClickListener(v -> {
            dialogBelManual(p);
            return true;
        });
        return baris;
    }

    // ================= kirim + bel =================

    private void kirimPesan() {
        String teks = masukan.getText().toString().trim();
        if (teks.isEmpty()) return;
        Roster.Entri pengirim = roster.cari(pengirimSlot);
        if (pengirim == null) {
            Toast.makeText(this, Bahasa.t("toastTambahDulu"),
                    Toast.LENGTH_SHORT).show();
            return;
        }

        RuangObrolan.Pesan p = new RuangObrolan.Pesan();
        p.id = RuangObrolan.idBaru("m");
        p.ts = System.currentTimeMillis();
        p.jenis = RuangObrolan.JENIS_PESAN;
        p.dariSlot = pengirim.slot;
        p.dariNama = pengirim.nama;
        p.teks = teks;
        if (adaKonteks) {
            p.adaRelay = true;
            p.ronde = konteksRonde;
            p.rantai = konteksRantai;
            p.balasKe = konteksPesan;
            p.relayDariNama = konteksDari;
        }

        RuangObrolan.Rencana rencana = RuangObrolan.rencana(
                teks, roster.daftar, pengirim.slot,
                adaKonteks ? konteksRonde : 0,
                adaKonteks ? konteksRantai : null,
                p.id);
        if (rencana.aksi == RuangObrolan.Rencana.DITUTUP) {
            p.rantaiDitutup = true;
        }
        RuangObrolan.tulisPesan(this, p);

        List<Roster.Entri> targetBel = new ArrayList<>();
        if (rencana.aksi == RuangObrolan.Rencana.RELAY) {
            for (Roster.Entri t : rencana.target) {
                RuangObrolan.Bel b = new RuangObrolan.Bel();
                b.id = RuangObrolan.idBaru("b");
                b.pesanId = p.id;
                b.ts = System.currentTimeMillis();
                b.dariSlot = pengirim.slot;
                b.dariNama = pengirim.nama;
                b.teks = teks;
                b.ronde = rencana.ronde;
                b.rantai = rencana.rantai;
                RuangObrolan.tambahBel(this, t.slot, b);
                targetBel.add(t);
            }
            tulisCatatan(Bahasa.t("belTerkirimCatatan")
                    .replace("{nama}", gabungNama(targetBel))
                    .replace("{n}", String.valueOf(rencana.ronde)));
        } else if (rencana.aksi == RuangObrolan.Rencana.DITUTUP) {
            tulisCatatan(RuangObrolan.TEKS_RANTAI_DITUTUP);
        }

        masukan.setText("");
        adaKonteks = false;
        gambarKonteks();
        gambarUmpan();
        sidikTerakhir = RuangObrolan.sidikUmpan(this);

        if (!targetBel.isEmpty()) {
            final Roster.Entri pertama = targetBel.get(0);
            new AlertDialog.Builder(this)
                    .setTitle(Bahasa.t("belDialogJudul"))
                    .setMessage(Bahasa.t("belDialogPesan")
                            .replace("{nama}", gabungNama(targetBel))
                            .replace("{pertama}", pertama.nama))
                    .setPositiveButton(Bahasa.t("bukaX")
                                    .replace("{nama}", pertama.nama),
                            (d, w) -> bukaJendelaAkun(pertama))
                    .setNegativeButton(Bahasa.t("nantiSaja"), null)
                    .show();
        }
    }

    /** Bel manual lewat tekan-lama gelembung: teruskan pesan ini ke satu
     *  akun lain, semantik ronde sama (konteks = ronde pesan sumber). */
    private void dialogBelManual(final RuangObrolan.Pesan p) {
        List<Roster.Entri> calon = new ArrayList<>();
        for (Roster.Entri e : roster.daftar) {
            if (e.slot != p.dariSlot) calon.add(e);
        }
        if (calon.isEmpty()) {
            Toast.makeText(this, Bahasa.t("toastTakAdaAkunLain"),
                    Toast.LENGTH_SHORT).show();
            return;
        }
        CharSequence[] nama = new CharSequence[calon.size()];
        for (int i = 0; i < calon.size(); i++) nama[i] = calon.get(i).nama;
        new AlertDialog.Builder(this)
                .setTitle(Bahasa.t("belManualJudul"))
                .setItems(nama, (d, w) -> belManual(p, calon.get(w)))
                .show();
    }

    private void belManual(RuangObrolan.Pesan p, Roster.Entri target) {
        int rondeKonteks = p.adaRelay ? p.ronde : 0;
        String rantai = p.adaRelay && p.rantai != null ? p.rantai : p.id;
        if (rondeKonteks >= RuangObrolan.MAKS_RONDE) {
            tulisCatatan(RuangObrolan.TEKS_RANTAI_DITUTUP);
            gambarUmpan();
            sidikTerakhir = RuangObrolan.sidikUmpan(this);
            return;
        }
        RuangObrolan.Bel b = new RuangObrolan.Bel();
        b.id = RuangObrolan.idBaru("b");
        b.pesanId = p.id;
        b.ts = System.currentTimeMillis();
        b.dariSlot = p.dariSlot;
        b.dariNama = p.dariNama;
        b.teks = p.teks;
        b.ronde = rondeKonteks + 1;
        b.rantai = rantai;
        RuangObrolan.tambahBel(this, target.slot, b);
        tulisCatatan(Bahasa.t("belTerkirimCatatan")
                .replace("{nama}", target.nama)
                .replace("{n}", String.valueOf(b.ronde)));
        gambarUmpan();
        sidikTerakhir = RuangObrolan.sidikUmpan(this);
        new AlertDialog.Builder(this)
                .setTitle(Bahasa.t("belDialogJudul"))
                .setMessage(Bahasa.t("belDialogPesanManual")
                        .replace("{nama}", target.nama))
                .setPositiveButton(Bahasa.t("bukaX")
                                .replace("{nama}", target.nama),
                        (d, w) -> bukaJendelaAkun(target))
                .setNegativeButton(Bahasa.t("nantiSaja"), null)
                .show();
    }

    private void tulisCatatan(String teks) {
        RuangObrolan.Pesan c = new RuangObrolan.Pesan();
        c.id = RuangObrolan.idBaru("c");
        c.ts = System.currentTimeMillis();
        c.jenis = RuangObrolan.JENIS_CATATAN;
        c.dariSlot = 0;
        c.dariNama = "";
        c.teks = teks;
        RuangObrolan.tulisPesan(this, c);
    }

    private void bukaJendelaAkun(Roster.Entri e) {
        Class<? extends AccountActivity> kelas = Slot.kelasUntuk(e.slot);
        if (kelas == null) return;
        e.pernahDibuka = true;
        roster.simpan(this);
        Intent intent = new Intent(this, kelas);
        intent.putExtra(AccountActivity.EXTRA_NAMA, e.nama);
        intent.putExtra(AccountActivity.EXTRA_SLOT, e.slot);
        startActivity(intent);
    }

    private static String gabungNama(List<Roster.Entri> daftar) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < daftar.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(daftar.get(i).nama);
        }
        return sb.toString();
    }

    private int dp(int v) {
        return Tema.dp(this, v);
    }
}
