package com.rasio.swap.core.entity;

public enum ContractOrderDirection {
    BUY(0, "Long"),
    SELL(1, "Short");

    ContractOrderDirection(int number, String description) {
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
