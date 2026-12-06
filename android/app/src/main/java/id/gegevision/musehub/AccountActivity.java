package id.gegevision.musehub;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.ValueCallback;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Jendela satu akun Muse. Subclass per slot hanya menyebut nomor slotnya;
 * proses + profil WebView-nya ditentukan manifest + HubApplication. Nama
 * tampilan akun datang dari roster lewat extra intent "nama_tampilan".
 * Login dilakukan user sendiri di dalam WebView ini — aplikasi tidak
 * pernah menyentuh kata sandi.
 */
public abstract class AccountActivity extends Activity implements AccountRuntime.Host {

    public static final String EXTRA_NAMA = "nama_tampilan";
    public static final String EXTRA_SLOT = "nomor_slot";

    protected abstract int slot();

    private static final int REQ_FILE = 41;
    private static final int REQ_MIC = 42;

    private FrameLayout root;
    private FrameLayout webContainer;
    private WebView popup;
    private ValueCallback<Uri[]> fileCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Chrome terang mengikuti shell desktop: bar --panel, halaman --bg.
        getWindow().setStatusBarColor(Tema.PANEL);
        getWindow().setNavigationBarColor(Tema.BG);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                        | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        String namaTampilan = getIntent() != null
                ? getIntent().getStringExtra(EXTRA_NAMA) : null;
        if (namaTampilan == null || namaTampilan.trim().isEmpty()) {
            namaTampilan = "Slot " + slot();
        }
        final int nomorSlot = slot();

        root = new FrameLayout(this);
        root.setBackgroundColor(Tema.BG);

        LinearLayout kolom = new LinearLayout(this);
        kolom.setOrientation(LinearLayout.VERTICAL);
        root.addView(kolom, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Bilah atas ala shell desktop: latar --panel, garis bawah --line.
        // Isi: tombol kembali (.btn.small), avatar piksel akun (aksennya),
        // nama akun 14sp/600 --txt, tombol Muat ulang (.btn.small) di kanan.
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Tema.PANEL);
        bar.setPadding(dp(12), 0, dp(12), 0);
        kolom.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));

        TextView kembali = Tema.tombolKecil(this, "‹");
        kembali.setTextSize(17);
        kembali.setPadding(dp(9), dp(2), dp(9), dp(4));
        kembali.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onBackPressed();
            }
        });
        bar.addView(kembali, new LinearLayout.LayoutParams(dp(34), dp(30)));

        PixelAvatarView avatar = new PixelAvatarView(this);
        avatar.setAkun(namaTampilan, Slot.warnaUntuk(nomorSlot),
                Slot.warnaTerangUntuk(nomorSlot));
        LinearLayout.LayoutParams lpAvatar = new LinearLayout.LayoutParams(dp(28), dp(28));
        lpAvatar.leftMargin = dp(10);
        bar.addView(avatar, lpAvatar);

        TextView judul = new TextView(this);
        judul.setText(namaTampilan);
        judul.setTextColor(Tema.TXT);
        judul.setTextSize(14);
        judul.setTypeface(judul.getTypeface(), android.graphics.Typeface.BOLD);
        judul.setSingleLine(true);
        judul.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lpJudul = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpJudul.leftMargin = dp(9);
        bar.addView(judul, lpJudul);

        TextView muatUlang = Tema.tombolKecil(this, "Muat ulang");
        muatUlang.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AccountRuntime.get().reload();
            }
        });
        bar.addView(muatUlang);

        // Garis pemisah 1dp --line di bawah bilah.
        View garis = new View(this);
        garis.setBackgroundColor(Tema.LINE);
        kolom.addView(garis, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));

        webContainer = new FrameLayout(this);
        kolom.addView(webContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Prober status/kuota runtime butuh konteks aplikasi + nomor slot
        // proses ini — pasang sebelum WebView diambil/dibuat.
        AccountRuntime.get().pasangKonteks(getApplicationContext(), nomorSlot);
        WebView wv = AccountRuntime.get().obtain(this, this);
        webContainer.addView(wv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
    }

    @Override
    protected void onDestroy() {
        AccountRuntime.get().release(this);
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (popup != null) {
            hidePopup(popup);
            return;
        }
        if (AccountRuntime.get().handleBack()) return;
        super.onBackPressed();
    }

    // ---- AccountRuntime.Host ----

    @Override
    public void showPopup(WebView p) {
        popup = p;
        root.addView(p, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    @Override
    public void hidePopup(WebView p) {
        if (p.getParent() instanceof ViewGroup) {
            ((ViewGroup) p.getParent()).removeView(p);
        }
        try {
            p.destroy();
        } catch (Throwable ignored) {
        }
        if (popup == p) popup = null;
    }

    @Override
    public void openFileChooser(ValueCallback<Uri[]> callback) {
        if (fileCallback != null) fileCallback.onReceiveValue(null);
        fileCallback = callback;
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(Intent.createChooser(intent, "Pilih berkas"), REQ_FILE);
        } catch (Throwable t) {
            fileCallback = null;
            callback.onReceiveValue(null);
        }
    }

    @Override
    public void requestMicPermission() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE && fileCallback != null) {
            Uri[] hasil = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                hasil = new Uri[]{data.getData()};
            }
            fileCallback.onReceiveValue(hasil);
            fileCallback = null;
        }
    }

    protected int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
