package id.gegevision.musehub;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Roster akun = DATA lokal aplikasi, bukan daftar bawaan. Disimpan sebagai
 * JSON di filesDir proses utama (roster.json). Tiap entri menempati satu
 * slot generik (lihat Slot). Nama tampilan sepenuhnya milik user.
 */
public final class Roster {

    public static final class Entri {
        public int slot;
        public String nama;
        public int warna;
        public long dibuat;
        public boolean pernahDibuka;
        /**
         * URL avatar hasil scrape halaman muse.ai (Task 18) — "" bila
         * belum pernah di-scrape. BUKAN foto custom: foto custom
         * tinggal di berkas `avatar-slot<N>.*` dan menang atas URL ini.
         */
        public String avatarUrl = "";
    }

    private static final String NAMA_BERKAS = "roster.json";

    public final List<Entri> daftar = new ArrayList<>();

    public static Roster muat(Context ctx) {
        Roster r = new Roster();
        try {
            File f = new File(ctx.getFilesDir(), NAMA_BERKAS);
            if (!f.isFile()) return r;
            byte[] data = new byte[(int) f.length()];
            FileInputStream in = new FileInputStream(f);
            int terbaca = 0;
            while (terbaca < data.length) {
                int n = in.read(data, terbaca, data.length - terbaca);
                if (n < 0) break;
                terbaca += n;
            }
            in.close();
            JSONArray arr = new JSONArray(new String(data, 0, terbaca, StandardCharsets.UTF_8));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Entri e = new Entri();
                e.slot = o.getInt("slot");
                e.nama = o.optString("nama", "");
                e.warna = o.optInt("warna", Slot.warnaUntuk(e.slot));
                e.dibuat = o.optLong("dibuat", 0);
                e.pernahDibuka = o.optBoolean("pernahDibuka", false);
                e.avatarUrl = o.optString("avatarUrl", "");
                if (e.slot >= 1 && e.slot <= Slot.MAKS && !e.nama.isEmpty()) {
                    r.daftar.add(e);
                }
            }
        } catch (Throwable t) {
            // Berkas rusak/hilang -> roster kosong; jangan bunuh aplikasi.
            r.daftar.clear();
        }
        return r;
    }

    public void simpan(Context ctx) {
        try {
            JSONArray arr = new JSONArray();
            for (Entri e : daftar) {
                JSONObject o = new JSONObject();
                o.put("slot", e.slot);
                o.put("nama", e.nama);
                o.put("warna", e.warna);
                o.put("dibuat", e.dibuat);
                o.put("pernahDibuka", e.pernahDibuka);
                if (e.avatarUrl != null && !e.avatarUrl.isEmpty()) {
                    o.put("avatarUrl", e.avatarUrl);
                }
                arr.put(o);
            }
            File f = new File(ctx.getFilesDir(), NAMA_BERKAS);
            FileOutputStream out = new FileOutputStream(f);
            out.write(arr.toString().getBytes(StandardCharsets.UTF_8));
            out.close();
        } catch (Throwable ignored) {
        }
    }

    public Entri cari(int slot) {
        for (Entri e : daftar) {
            if (e.slot == slot) return e;
        }
        return null;
    }

    /** Slot bebas terendah (1..MAKS), atau -1 bila semua terpakai. */
    public int slotBebasTerendah() {
        for (int s = 1; s <= Slot.MAKS; s++) {
            if (cari(s) == null) return s;
        }
        return -1;
    }

    public Entri tambah(String nama) {
        int s = slotBebasTerendah();
        if (s < 0) return null;
        Entri e = new Entri();
        e.slot = s;
        e.nama = nama;
        e.warna = Slot.warnaUntuk(s);
        e.dibuat = System.currentTimeMillis();
        e.pernahDibuka = false;
        daftar.add(e);
        return e;
    }

    public void hapus(int slot) {
        for (int i = daftar.size() - 1; i >= 0; i--) {
            if (daftar.get(i).slot == slot) daftar.remove(i);
        }
    }
}
