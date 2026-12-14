package com.rasio.shared.storage;

import java.nio.file.Paths;
import java.time.Clock;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Bean ObjectStorage. storage.provider = local (default) | s3.
 * Hanya @Value (bukan @ConfigurationProperties).
 * Kredensial S3 hanya dari env: R2_ENDPOINT, R2_ACCESS_KEY_ID, R2_SECRET_ACCESS_KEY, R2_BUCKET,
 * R2_BUCKET_PRIVATE (opsional; kosong = bucket public + prefix "private/"), R2_PUBLIC_BASE_URL.
 * Mode local: semua properti boleh kosong.
 * ponytail: default-avatar-url dibaca di sini dan diakses lewat getter; controller berikutnya menyuntik StorageConfig.
 */
@Configuration
public class StorageConfig {

    static final String LOCAL_PUBLIC_BASE = "/storage/public";

    @Value("${storage.asset-base-url:}")
    private String assetBaseUrl;

    @Value("${storage.default-avatar-url:}")
    private String defaultAvatarUrl;

    @Value("${storage.upload.max-bytes:" + ImageUploadService.DEFAULT_MAX_BYTES + "}")
    private long uploadMaxBytes;

    /** Prioritas: storage.default-avatar-url, lalu {storage.asset-base-url}/defaultavatar.png; keduanya kosong -> "" (tanpa host hardcode). */
    public String getDefaultAvatarUrl() {
        if (defaultAvatarUrl != null && !defaultAvatarUrl.trim().isEmpty()) {
            return defaultAvatarUrl.trim();
        }
        String base = LocalObjectStorage.stripTrailingSlash(assetBaseUrl);
        return base.isEmpty() ? "" : base + "/defaultavatar.png";
    }

    @Bean
    @ConditionalOnMissingBean(ObjectStorage.class)
    @ConditionalOnProperty(name = "storage.provider", havingValue = "local", matchIfMissing = true)
    public LocalObjectStorage localObjectStorage(
            @Value("${storage.local.dir:./data/storage}") String dir,
            @Value("${storage.local.signing-secret:${LOCAL_STORAGE_SIGNING_SECRET:}}") String signingSecret) {
        String base = assetBaseUrl.isEmpty() ? LOCAL_PUBLIC_BASE : assetBaseUrl;
        return new LocalObjectStorage(Paths.get(dir), base, signingSecret, Clock.systemUTC());
    }

    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean(ObjectStorage.class)
    @ConditionalOnProperty(name = "storage.provider", havingValue = "s3")
    public ObjectStorage s3ObjectStorage(
            @Value("${storage.s3.endpoint:${R2_ENDPOINT:}}") String endpoint,
            @Value("${storage.s3.region:auto}") String region,
            @Value("${storage.s3.path-style:false}") boolean pathStyle,
            @Value("${storage.s3.access-key-id:${R2_ACCESS_KEY_ID:}}") String accessKeyId,
            @Value("${storage.s3.secret-access-key:${R2_SECRET_ACCESS_KEY:}}") String secretAccessKey,
            @Value("${storage.s3.bucket-public:${R2_BUCKET:}}") String bucketPublic,
            @Value("${storage.s3.bucket-private:${R2_BUCKET_PRIVATE:}}") String bucketPrivate,
            @Value("${storage.s3.public-base-url:${R2_PUBLIC_BASE_URL:}}") String publicBaseUrl) {
        String base = !assetBaseUrl.isEmpty() ? assetBaseUrl : publicBaseUrl;
        if (endpoint.isEmpty() || accessKeyId.isEmpty() || secretAccessKey.isEmpty() || bucketPublic.isEmpty() || base.isEmpty()) {
            // fail fast hanya untuk s3; nama variabel saja, tanpa nilai
            throw new IllegalStateException("storage.provider=s3 requires R2_ENDPOINT, R2_ACCESS_KEY_ID, "
                    + "R2_SECRET_ACCESS_KEY, R2_BUCKET and R2_PUBLIC_BASE_URL (or storage.asset-base-url)");
        }
        return S3ObjectStorage.create(endpoint, region, accessKeyId, secretAccessKey, pathStyle, bucketPublic, bucketPrivate, base);
    }

    @Bean
    @ConditionalOnMissingBean(ImageUploadService.class)
    public ImageUploadService imageUploadService(ObjectStorage storage) {
        return new ImageUploadService(storage, uploadMaxBytes);
    }
}
