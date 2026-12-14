package com.rasio.swap.core.entity;

/**
 * Status order posisi pengguna
 */
public enum ContractOrderStatus {
    // Status posisi pengguna
    // 1: posisi terbuka / 2: ditutup oleh pengguna / 3: ditutup paksa / 4: order pembukaan posisi aktif / 5: ditutup lewat take profit atau stop loss / 6: posisi salinan terbuka / 7: posisi salinan ditutup
    MARKET_IN_THE_POSITION(1, "Posisi terbuka"),
    MARKET_USER_CLOSE_OUT(2, "Posisi ditutup pengguna"),
    MARKET_FORCED_CLOSE_OUT(3, "Posisi ditutup paksa"),
    MARKET_ENTRUST_IN_THE_POSITION(4, "Posisi dari order masih terbuka"),
    MARKET_STOP_PROFIT_LOSS_CLOSE_OUT(5, "Posisi ditutup oleh take profit/stop loss"),
    MARKET_FOLLOW_IN_THE_POSITION(6, "Posisi copy trading terbuka"),
    MARKET_FOLLOW_CLOSE_OUT(7, "Posisi copy trading ditutup");

    ContractOrderStatus(int number, String description) {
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
