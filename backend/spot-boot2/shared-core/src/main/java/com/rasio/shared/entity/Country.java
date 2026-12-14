package com.rasio.shared.entity;

import lombok.Data;

import javax.persistence.Entity;
import javax.persistence.Id;

/**
 * Negara
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 10 Februari 2020
 */
@Data
@Entity
public class Country {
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

    private int sort;

}
