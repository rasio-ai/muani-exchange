package com.rasio.shared.entity;

import lombok.Data;

import javax.persistence.Id;

@Data
public class CountryVo {
    /**
     * Nama dalam bahasa Mandarin
     */
    @Id
    private String zhName;

    /**
     * Nama dalam bahasa Inggris
     */
    private String enName;

    /**
     * Kode telepon negara
     */
    private String areaCode;
    /**
     * Bahasa
     */
    private String language;

    /**
     * Singkatan mata uang setempat
     */
    private String localCurrency;
    /***
     * Terjemahan multibahasa
     */
    private String translation;

    private int sort;
}
