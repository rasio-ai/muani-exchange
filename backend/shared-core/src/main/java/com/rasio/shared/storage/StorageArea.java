package com.rasio.shared.storage;

/** PUBLIC = aset non-sensitif (URL stabil lewat asset base URL); PRIVATE = dokumen sensitif (KYC), hanya lewat presigned URL. */
public enum StorageArea {
    PUBLIC, PRIVATE
}
