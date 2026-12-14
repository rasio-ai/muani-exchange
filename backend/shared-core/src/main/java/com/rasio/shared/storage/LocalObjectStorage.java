package com.rasio.shared.storage;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Penyimpanan di disk: {root}/public dan {root}/private. Untuk dev/test tanpa akun cloud.
 * presignGet menghasilkan path relatif "/storage/private/{key}?expires=..&sig=.." (HMAC-SHA256);
 * controller penyaji dibuat nanti dan memanggil {@link #verifyAndOpen}.
 * ponytail: contentType dan length diabaikan (tidak disimpan); path penyaji tetap. Tambah sidecar metadata / properti bila controller butuh.
 */
public class LocalObjectStorage implements ObjectStorage {

    private static final Logger log = LoggerFactory.getLogger(LocalObjectStorage.class);
    public static final String PRIVATE_SERVE_PATH = "/storage/private";

    private final Path root;
    private final String assetBaseUrl;
    private final Clock clock;
    private byte[] secret; // lazy bila kosong, agar boot modul yang tidak memakai presign tidak berisik

    public LocalObjectStorage(Path root, String assetBaseUrl, String signingSecret, Clock clock) {
        this.root = root.toAbsolutePath().normalize();
        this.assetBaseUrl = stripTrailingSlash(assetBaseUrl);
        this.clock = clock;
        this.secret = (signingSecret == null || signingSecret.trim().isEmpty())
                ? null : signingSecret.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public void put(StorageArea area, String key, InputStream in, long length, String contentType) {
        Path p = resolve(area, key);
        try {
            Files.createDirectories(p.getParent());
            Files.copy(in, p, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void delete(StorageArea area, String key) {
        try {
            Files.deleteIfExists(resolve(area, key));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public String publicUrl(String key) {
        ObjectStorage.requireSafeKey(key);
        return assetBaseUrl + "/" + key;
    }

    @Override
    public String presignGet(String key, Duration ttl) {
        ObjectStorage.requireSafeKey(key);
        if (ttl == null || ttl.isNegative() || ttl.isZero()) {
            throw new IllegalArgumentException("ttl must be positive");
        }
        long expires = clock.instant().plus(ttl).getEpochSecond();
        return PRIVATE_SERVE_PATH + "/" + key + "?expires=" + expires + "&sig=" + sign(key, expires);
    }

    /**
     * Memverifikasi token lalu membuka objek PRIVATE.
     * @throws SecurityException bila sig salah atau kadaluarsa
     * @throws IOException bila objek tidak ada
     */
    public InputStream verifyAndOpen(String key, long expires, String sig) throws IOException {
        ObjectStorage.requireSafeKey(key);
        byte[] expected = sign(key, expires).getBytes(StandardCharsets.US_ASCII);
        byte[] given = sig == null ? new byte[0] : sig.getBytes(StandardCharsets.US_ASCII);
        if (!MessageDigest.isEqual(expected, given)) {
            throw new SecurityException("bad signature");
        }
        if (clock.instant().getEpochSecond() > expires) {
            throw new SecurityException("expired");
        }
        return open(StorageArea.PRIVATE, key);
    }

    /** Membuka objek PUBLIC. @throws NoSuchFileException bila bukan file biasa (direktori ditolak: tanpa listing). */
    public InputStream openPublic(String key) throws IOException {
        return open(StorageArea.PUBLIC, key);
    }

    private InputStream open(StorageArea area, String key) throws IOException {
        Path p = resolve(area, key);
        if (!Files.isRegularFile(p)) {
            throw new NoSuchFileException(key);
        }
        return Files.newInputStream(p);
    }

    private Path resolve(StorageArea area, String key) {
        ObjectStorage.requireSafeKey(key);
        Path base = root.resolve(area == StorageArea.PUBLIC ? "public" : "private").normalize();
        Path p = base.resolve(key).normalize();
        if (!p.startsWith(base)) { // defense in depth
            throw new IllegalArgumentException("invalid storage key");
        }
        return p;
    }

    private String sign(String key, long expires) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret(), "HmacSHA256"));
            byte[] raw = mac.doFinal((key + "\n" + expires).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(raw.length * 2);
            for (byte b : raw) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private synchronized byte[] secret() {
        if (secret == null) {
            secret = new byte[32];
            new SecureRandom().nextBytes(secret);
            log.warn("storage.local.signing-secret / LOCAL_STORAGE_SIGNING_SECRET is empty: using a random per-process secret; "
                    + "signed URLs become invalid after restart and are not valid across instances");
        }
        return secret;
    }

    static String stripTrailingSlash(String s) {
        if (s == null) {
            return "";
        }
        String t = s.trim();
        while (t.endsWith("/")) {
            t = t.substring(0, t.length() - 1);
        }
        return t;
    }
}
