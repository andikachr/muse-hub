package id.gegevision.musehub;

/**
 * Nomor versi aplikasi. Sumber kebenarannya ganda secara sadar: pipa
 * build (build-apk.sh VERSION_CODE/VERSION_NAME) yang menentukan badging
 * APK, dan konstanta ini yang dibaca UI (footer, Pengaturan, Catatan
 * Pembaruan, Cek Pembaruan). Naikkan keduanya bersamaan tiap rilis.
 */
public final class Versi {

    public static final String NAMA = "1.6.0";
    public static final int KODE = 7;

    private Versi() {
    }
}
