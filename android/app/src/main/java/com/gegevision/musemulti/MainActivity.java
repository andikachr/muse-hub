package com.gegevision.musemulti;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.webkit.ProfileStore;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Muse Multi Mobile v0.1
 *
 * One Activity, a tab strip of accounts, one WebView per account.
 *
 * HONEST LIMITATION (also shown in the app UI):
 * Android WebView does NOT offer desktop-style session partitions.
 * If the device's WebView provider supports WebViewFeature.MULTI_PROFILE
 * (androidx.webkit), each account gets its own named profile with separate
 * cookies/storage — the closest Android equivalent. On devices/providers
 * without that feature, ALL accounts share the default profile and cookies
 * can bleed between accounts. This is never equivalent to the desktop app.
 */
public class MainActivity extends Activity {

    private static final String HOME_URL = "https://muse.ai";
    private static final String PREFS = "accounts";
    private static final String KEY_ACCOUNTS = "list"; // lines of id<TAB>name
    private static final String KEY_COUNTER = "counter";

    private static class Account {
        final String id;   // stable internal id, also basis for profile name
        String name;       // free-form display name
        Account(String id, String name) { this.id = id; this.name = name; }
    }

    private final List<Account> accounts = new ArrayList<>();
    private final Map<String, WebView> webViews = new LinkedHashMap<>();
    private String activeId = null;
    private boolean multiProfile = false;

    private LinearLayout tabStrip;
    private FrameLayout webContainer;
    private TextView statusLine;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        multiProfile = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE);
        CookieManager.getInstance().setAcceptCookie(true);

        // ---------- layout ----------
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(24, 24, 27));

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(12), dp(8), dp(8), dp(8));

        TextView title = new TextView(this);
        title.setText("Muse Multi");
        title.setTextColor(Color.WHITE);
        title.setTextSize(17);
        title.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topBar.addView(title);

        Button addBtn = new Button(this);
        addBtn.setText("+ Akun");
        addBtn.setOnClickListener(v -> showAddDialog());
        topBar.addView(addBtn);
        root.addView(topBar);

        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        tabStrip = new LinearLayout(this);
        tabStrip.setOrientation(LinearLayout.HORIZONTAL);
        tabStrip.setPadding(dp(8), dp(2), dp(8), dp(6));
        scroll.addView(tabStrip);
        root.addView(scroll);

        statusLine = new TextView(this);
        statusLine.setTextSize(11);
        statusLine.setTextColor(Color.rgb(212, 212, 216));
        statusLine.setPadding(dp(12), dp(2), dp(12), dp(6));
        statusLine.setText(multiProfile
                ? "Profil terpisah per akun: DIDUKUNG WebView perangkat ini (cookie/penyimpanan per profil)."
                : "PERINGATAN: WebView perangkat ini TIDAK mendukung profil terpisah — semua akun berbagi cookie yang sama (batasan Android WebView, tidak setara desktop).");
        root.addView(statusLine);

        webContainer = new FrameLayout(this);
        webContainer.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(webContainer);

        setContentView(root);

        // ---------- data ----------
        loadAccounts();
        if (accounts.isEmpty()) {
            addAccountInternal("Akun 1");
            saveAccounts();
        }
        rebuildTabs();
        switchTo(accounts.get(0).id);
    }

    // ---------- accounts ----------

    private String profileNameFor(String accountId) {
        // Profile names become directory names; keep them tame.
        return "mm_" + accountId.replaceAll("[^a-zA-Z0-9_]", "_");
    }

    private void addAccountInternal(String name) {
        SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
        int n = p.getInt(KEY_COUNTER, 0) + 1;
        p.edit().putInt(KEY_COUNTER, n).apply();
        accounts.add(new Account("a" + n, name));
    }

    private void loadAccounts() {
        accounts.clear();
        String raw = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_ACCOUNTS, "");
        if (raw == null || raw.isEmpty()) return;
        for (String line : raw.split("\n")) {
            int t = line.indexOf('\t');
            if (t > 0) accounts.add(new Account(line.substring(0, t), line.substring(t + 1)));
        }
    }

    private void saveAccounts() {
        StringBuilder sb = new StringBuilder();
        for (Account a : accounts) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(a.id).append('\t').append(a.name.replace('\t', ' ').replace('\n', ' '));
        }
        getSharedPreferences(PREFS, MODE_PRIVATE)
                .edit().putString(KEY_ACCOUNTS, sb.toString()).apply();
    }

    private void showAddDialog() {
        EditText input = new EditText(this);
        input.setHint("Nama akun, bebas");
        new AlertDialog.Builder(this)
                .setTitle("Tambah akun")
                .setView(input)
                .setPositiveButton("Tambah", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) name = "Akun " + (accounts.size() + 1);
                    addAccountInternal(name);
                    saveAccounts();
                    rebuildTabs();
                    switchTo(accounts.get(accounts.size() - 1).id);
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void confirmDelete(Account a) {
        new AlertDialog.Builder(this)
                .setTitle("Hapus akun")
                .setMessage("Hapus \"" + a.name + "\"? WebView akun ini ditutup"
                        + (multiProfile ? " dan profilnya (cookie/login) dihapus." : "."))
                .setPositiveButton("Hapus", (d, w) -> deleteAccount(a))
                .setNegativeButton("Batal", null)
                .show();
    }

    private void deleteAccount(Account a) {
        WebView wv = webViews.remove(a.id);
        if (wv != null) {
            webContainer.removeView(wv);
            wv.destroy();
        }
        if (multiProfile) {
            try {
                ProfileStore.getInstance().deleteProfile(profileNameFor(a.id));
            } catch (Exception ignored) {
                // Profile may not exist if the WebView was never created.
            }
        }
        accounts.remove(a);
        if (accounts.isEmpty()) {
            addAccountInternal("Akun 1");
        }
        saveAccounts();
        rebuildTabs();
        if (a.id.equals(activeId) || activeId == null) {
            activeId = null;
            switchTo(accounts.get(0).id);
        }
    }

    // ---------- tabs & webviews ----------

    private void rebuildTabs() {
        tabStrip.removeAllViews();
        for (Account a : accounts) {
            Button chip = new Button(this);
            chip.setText(a.name);
            chip.setAllCaps(false);
            boolean active = a.id.equals(activeId);
            chip.setTextColor(active ? Color.BLACK : Color.WHITE);
            chip.setBackgroundColor(active ? Color.rgb(217, 119, 87) : Color.rgb(52, 52, 58));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(6), 0);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> switchTo(a.id));
            chip.setOnLongClickListener(v -> {
                confirmDelete(a);
                return true;
            });
            tabStrip.addView(chip);
        }
    }

    private void switchTo(String id) {
        activeId = id;
        WebView wv = webViews.get(id);
        if (wv == null) {
            wv = createWebView(id);
            webViews.put(id, wv);
        }
        webContainer.removeAllViews();
        webContainer.addView(wv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        rebuildTabs();
    }

    private WebView createWebView(String accountId) {
        WebView wv = new WebView(this);
        if (multiProfile) {
            String pname = profileNameFor(accountId);
            try {
                ProfileStore.getInstance().getOrCreateProfile(pname);
                // Must be set before the WebView loads anything.
                WebViewCompat.setProfile(wv, pname);
            } catch (Exception e) {
                Toast.makeText(this, "Gagal memasang profil terpisah: " + e.getMessage(),
                        Toast.LENGTH_LONG).show();
            }
        }
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(false);
        wv.setWebViewClient(new WebViewClient());
        wv.loadUrl(HOME_URL);
        return wv;
    }

    // ---------- lifecycle ----------

    @Override
    public void onBackPressed() {
        WebView wv = (activeId != null) ? webViews.get(activeId) : null;
        if (wv != null && wv.canGoBack()) {
            wv.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        for (WebView wv : webViews.values()) wv.destroy();
        webViews.clear();
        super.onDestroy();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
