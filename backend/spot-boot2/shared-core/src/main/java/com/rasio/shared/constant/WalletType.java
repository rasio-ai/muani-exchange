package com.rasio.shared.constant;

public enum WalletType {
    SPOT(0, "Dompet perdagangan spot"),
    SWAP(1, "Dompet kontrak"),
    SECOND(2, "Dompet kontrak detik");

    WalletType(int number, String description) {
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
