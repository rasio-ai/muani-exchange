package com.rasio.shared.storage;

import java.io.InputStream;
import java.time.Duration;

/**
 * Penyimpanan objek. Pemanggil hanya menyebut area (PUBLIC/PRIVATE); pemetaan ke bucket/direktori ada di implementasi.
 */
public interface ObjectStorage {

    /** Menyimpan objek. {@code in} tidak ditutup oleh implementasi. Key yang tidak aman -> IllegalArgumentException. */
    void put(StorageArea area, String key, InputStream in, long length, String contentType);

    void delete(StorageArea area, String key);

    /** assetBaseUrl + "/" + key. Tanpa panggilan jaringan. Hanya bermakna untuk area PUBLIC. */
    String publicUrl(String key);

    /** URL baca berumur pendek. Hanya untuk area PRIVATE. */
    String presignGet(String key, Duration ttl);

    /**
     * Validasi key (anti path traversal). Whitelist ketat: [A-Za-z0-9._/-], tanpa "..", tanpa segmen kosong,
     * tanpa awalan "/", tanpa backslash/karakter kontrol.
     * ponytail: tidak menangani nama khusus Windows (CON, NUL, ...); whitelist sudah menutup ':' (ADS). Tambah bila host produksi Windows.
     */
    static void requireSafeKey(String key) {
        if (key == null || key.isEmpty() || key.length() > 1024) {
            throw new IllegalArgumentException("invalid storage key");
        }
        if (key.charAt(0) == '/' || key.contains("..") || key.contains("//") || key.charAt(key.length() - 1) == '/') {
            throw new IllegalArgumentException("invalid storage key");
        }
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == '.' || c == '_' || c == '-' || c == '/';
            if (!ok) {
                throw new IllegalArgumentException("invalid storage key");
            }
        }
    }
}
