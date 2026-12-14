package com.rasio.shared.entity;


import lombok.Data;

import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;

@Entity
@Data
public class InitPlate {

    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;



    //Pasangan perdagangan
    private String symbol;
    //Harga awal fase kenaikan
    private String finalPrice;
    //Harga akhir fase kenaikan
    private String initPrice;
    //Durasi fase kenaikan
    private String relativeTime ;

    //Faktor gangguan 0-70
    private String interferenceFactor;



}
