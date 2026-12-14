package com.rasio.shared.storage;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.UUID;

/**
 * Validasi + simpan gambar. Kelas biasa (tanpa Spring) agar bisa diuji langsung.
 * Aturan: batas ukuran eksplisit; tipe dari magic bytes (JPEG/PNG/GIF saja); ekstensi dari tipe terdeteksi,
 * bukan nama file pengguna; key = prefix/yyyy/MM/dd/uuid.ext; tanpa file temp; isi file tidak pernah dilog.
 * Pelanggaran -> IllegalArgumentException (controller memetakan ke respons error).
 * ponytail: hanya cek magic bytes; file polyglot (gambar sah + payload tambahan) lolos. Sajikan dari domain aset terpisah
 * dengan Content-Type benar + nosniff; jalur upgrade: decode/re-encode lewat ImageIO.
 */
public class ImageUploadService {

    public static final long DEFAULT_MAX_BYTES = 5L * 1024 * 1024;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy/MM/dd").withZone(ZoneOffset.UTC);

    private final ObjectStorage storage;
    private final long maxBytes;

    public ImageUploadService(ObjectStorage storage, long maxBytes) {
        if (maxBytes <= 0) {
            throw new IllegalArgumentException("maxBytes must be positive");
        }
        this.storage = storage;
        this.maxBytes = maxBytes;
    }

    public UploadResult uploadPublic(String keyPrefix, byte[] data, String originalFileName) {
        return upload(StorageArea.PUBLIC, keyPrefix, data);
    }

    public UploadResult uploadPublic(String keyPrefix, InputStream in, long declaredSize, String originalFileName) {
        return upload(StorageArea.PUBLIC, keyPrefix, readBounded(in, declaredSize));
    }

    public UploadResult uploadPrivate(String keyPrefix, byte[] data, String originalFileName) {
        return upload(StorageArea.PRIVATE, keyPrefix, data);
    }

    public UploadResult uploadPrivate(String keyPrefix, InputStream in, long declaredSize, String originalFileName) {
        return upload(StorageArea.PRIVATE, keyPrefix, readBounded(in, declaredSize));
    }

    /** Menerima "data:image/png;base64,XXXX" atau base64 polos. Panjang dicek SEBELUM decode. */
    public byte[] decodeBase64Image(String dataUriOrBase64) {
        if (dataUriOrBase64 == null) {
            throw new IllegalArgumentException("empty image");
        }
        String s = dataUriOrBase64;
        if (s.startsWith("data:")) {
            int comma = s.indexOf(',');
            if (comma < 0 || !s.substring(0, comma).contains(";base64")) {
                throw new IllegalArgumentException("invalid data URI");
            }
            s = s.substring(comma + 1);
        }
        long maxEncoded = ((maxBytes + 2) / 3) * 4 + 1024; // + slack untuk newline gaya MIME
        if (s.length() > maxEncoded) {
            throw new IllegalArgumentException("image too large");
        }
        byte[] data;
        try {
            // decoder ketat (MIME decoder diam-diam membuang karakter ilegal); hanya whitespace yang dibuang
            data = Base64.getDecoder().decode(s.replaceAll("\\s", ""));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("invalid base64");
        }
        if (data.length > maxBytes) {
            throw new IllegalArgumentException("image too large");
        }
        return data;
    }

    private UploadResult upload(StorageArea area, String keyPrefix, byte[] data) {
        if (data == null || data.length == 0) {
            throw new IllegalArgumentException("empty image");
        }
        if (data.length > maxBytes) {
            throw new IllegalArgumentException("image too large");
        }
        String[] type = detect(data); // {contentType, ext}
        String key = buildKey(keyPrefix, type[1]);
        ObjectStorage.requireSafeKey(key);
        storage.put(area, key, new ByteArrayInputStream(data), data.length, type[0]);
        return new UploadResult(key, area == StorageArea.PUBLIC ? storage.publicUrl(key) : null, type[0], data.length);
    }

    private static String buildKey(String keyPrefix, String ext) {
        String p = keyPrefix == null ? "" : keyPrefix.trim();
        while (p.endsWith("/")) {
            p = p.substring(0, p.length() - 1);
        }
        return (p.isEmpty() ? "" : p + "/") + DATE.format(Instant.now()) + "/" + UUID.randomUUID() + ext;
    }

    private byte[] readBounded(InputStream in, long declaredSize) {
        if (in == null) {
            throw new IllegalArgumentException("empty image");
        }
        if (declaredSize > maxBytes) {
            throw new IllegalArgumentException("image too large");
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream((int) Math.min(Math.max(declaredSize, 0), 64 * 1024));
            byte[] buf = new byte[8192];
            long total = 0;
            int n;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > maxBytes) {
                    throw new IllegalArgumentException("image too large");
                }
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** @return {contentType, extension}; IllegalArgumentException bila bukan JPEG/PNG/GIF. */
    static String[] detect(byte[] d) {
        if (d.length >= 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8 && (d[2] & 0xFF) == 0xFF) {
            return new String[]{"image/jpeg", ".jpg"};
        }
        if (d.length >= 8 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G'
                && d[4] == 0x0D && d[5] == 0x0A && d[6] == 0x1A && d[7] == 0x0A) {
            return new String[]{"image/png", ".png"};
        }
        if (d.length >= 6 && d[0] == 'G' && d[1] == 'I' && d[2] == 'F' && d[3] == '8'
                && (d[4] == '7' || d[4] == '9') && d[5] == 'a') {
            return new String[]{"image/gif", ".gif"};
        }
        throw new IllegalArgumentException("unsupported image type");
    }
}
