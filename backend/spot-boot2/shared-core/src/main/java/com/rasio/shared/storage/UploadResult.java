package com.rasio.shared.storage;

public final class UploadResult {
    private final String key;
    private final String publicUrl; // null untuk upload private
    private final String contentType;
    private final long size;

    public UploadResult(String key, String publicUrl, String contentType, long size) {
        this.key = key;
        this.publicUrl = publicUrl;
        this.contentType = contentType;
        this.size = size;
    }

    public String getKey() {
        return key;
    }

    public String getPublicUrl() {
        return publicUrl;
    }

    public String getContentType() {
        return contentType;
    }

    public long getSize() {
        return size;
    }
}
