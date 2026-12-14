package com.rasio.shared.storage;

import java.io.InputStream;
import java.net.URI;
import java.time.Duration;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

/**
 * S3-compatible (Cloudflare R2, B2, AWS S3, SeaweedFS) lewat AWS SDK v2 + endpointOverride.
 * <p>
 * Dua bucket: public dan private. Bila bucket private kosong, area PRIVATE memakai bucket public dengan prefix
 * "private/". PERINGATAN: itu hanya aman bila domain publik TIDAK menyajikan prefix "private/";
 * untuk KYC di produksi pakai bucket private terpisah.
 * ponytail: tanpa retry/timeout kustom (default SDK), tanpa multipart. Tambah bila ukuran objek naik di atas beberapa MiB.
 */
public class S3ObjectStorage implements ObjectStorage, AutoCloseable {

    static final String PRIVATE_PREFIX = "private/";

    private final S3Client s3;
    private final S3Presigner presigner;
    private final String bucketPublic;
    private final String bucketPrivate;
    private final String privatePrefix;
    private final String assetBaseUrl;

    public S3ObjectStorage(S3Client s3, S3Presigner presigner, String bucketPublic, String bucketPrivate, String assetBaseUrl) {
        if (bucketPublic == null || bucketPublic.trim().isEmpty()) {
            throw new IllegalArgumentException("public bucket is required");
        }
        this.s3 = s3;
        this.presigner = presigner;
        this.bucketPublic = bucketPublic.trim();
        boolean separate = bucketPrivate != null && !bucketPrivate.trim().isEmpty();
        this.bucketPrivate = separate ? bucketPrivate.trim() : this.bucketPublic;
        this.privatePrefix = separate ? "" : PRIVATE_PREFIX;
        this.assetBaseUrl = LocalObjectStorage.stripTrailingSlash(assetBaseUrl);
    }

    /**
     * Membangun klien dengan url-connection-client (tanpa apache-client/netty).
     * Checksum WHEN_REQUIRED: R2 dan banyak server S3-compatible menolak checksum trailer bawaan SDK baru.
     */
    public static S3ObjectStorage create(String endpoint, String region, String accessKeyId, String secretAccessKey,
                                         boolean pathStyle, String bucketPublic, String bucketPrivate, String assetBaseUrl) {
        URI uri = URI.create(endpoint);
        Region r = Region.of(region == null || region.trim().isEmpty() ? "auto" : region.trim());
        StaticCredentialsProvider creds = StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKeyId, secretAccessKey));
        S3Configuration conf = S3Configuration.builder().pathStyleAccessEnabled(pathStyle).build();
        S3Client client = S3Client.builder()
                .endpointOverride(uri).region(r).credentialsProvider(creds).serviceConfiguration(conf)
                .httpClientBuilder(UrlConnectionHttpClient.builder())
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                .build();
        S3Presigner presigner = S3Presigner.builder()
                .endpointOverride(uri).region(r).credentialsProvider(creds).serviceConfiguration(conf)
                .build();
        return new S3ObjectStorage(client, presigner, bucketPublic, bucketPrivate, assetBaseUrl);
    }

    @Override
    public void put(StorageArea area, String key, InputStream in, long length, String contentType) {
        ObjectStorage.requireSafeKey(key);
        PutObjectRequest.Builder req = PutObjectRequest.builder()
                .bucket(bucket(area)).key(objectKey(area, key)).contentLength(length);
        if (contentType != null) {
            req.contentType(contentType);
        }
        s3.putObject(req.build(), RequestBody.fromInputStream(in, length));
    }

    @Override
    public void delete(StorageArea area, String key) {
        ObjectStorage.requireSafeKey(key);
        s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket(area)).key(objectKey(area, key)).build());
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
        GetObjectRequest get = GetObjectRequest.builder()
                .bucket(bucketPrivate).key(objectKey(StorageArea.PRIVATE, key)).build();
        return presigner.presignGetObject(GetObjectPresignRequest.builder()
                .signatureDuration(ttl).getObjectRequest(get).build()).url().toString();
    }

    @Override
    public void close() {
        s3.close();
        presigner.close();
    }

    private String bucket(StorageArea area) {
        return area == StorageArea.PUBLIC ? bucketPublic : bucketPrivate;
    }

    private String objectKey(StorageArea area, String key) {
        return area == StorageArea.PRIVATE ? privatePrefix + key : key;
    }
}
