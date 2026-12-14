package com.rasio.swap.core.entity;

/**
 * Status order pengguna
 */
public enum ContractOrderEntrustStatus {

    // Status order pengguna
    //1: order aktif / 2: dibatalkan / 3: order gagal / 4: order berhasil
    ENTRUST_ING(0, "Berjalan"),
    ENTRUST_CANCEL(1, "Dibatalkan"),
    ENTRUST_FAILURE(2, "Gagal"),
    ENTRUST_SUCCESS(3, "Terisi");

    ContractOrderEntrustStatus(int number, String description) {
        this.code = number;
        this.description = description;
    }
    private int code;
    private String description;
    public int getCode() {
        return code;
    }
    public String getDescription() {
        return description;
    }
}
