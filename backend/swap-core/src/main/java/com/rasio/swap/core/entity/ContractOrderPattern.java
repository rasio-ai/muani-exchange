package com.rasio.swap.core.entity;

public enum ContractOrderPattern {
    CROSSED(0, "Margin cross"),
    FIXED(1, "Margin isolated");

    ContractOrderPattern(int number, String description) {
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
