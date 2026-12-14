package com.rasio.swap.core.entity;

public enum ContractOrderEntrustType {
    OPEN(0, "Buka posisi"),
    CLOSE(1, "Tutup posisi");

    ContractOrderEntrustType(int number, String description) {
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
