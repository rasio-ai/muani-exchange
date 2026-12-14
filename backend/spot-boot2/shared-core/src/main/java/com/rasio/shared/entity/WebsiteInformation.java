package com.rasio.shared.entity;

import lombok.Data;

import javax.persistence.*;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description
 * @date 2019/1/25 17:19
 */
@Entity
@Data
@Table(name = "website_information")
public class WebsiteInformation {
    @Id
    private Long id;
    /**
     * Nama
     */
    private String name;
    /**
     * logo
     */
    private String logo;
    /**
     * Ikon bilah alamat
     */
    private String addressIcon;
    /**
     * Alamat situs web
     */
    private String url;
    /**
     * Kata kunci
     */
    private String keywords;
    /**
     * Deskripsi
     */
    private String description;
    /**
     * Informasi hak cipta
     */
    private String copyright;
    /**
     * Kode pos
     */
    private String postcode;
    /**
     * Informasi kontak
     */
    private String contact;
    /**
     * Informasi lainnya
     */
    @Column(columnDefinition = "TEXT")
    private String otherInformation;
}
