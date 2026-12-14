package com.rasio.shared.entity;

import lombok.Data;

import javax.persistence.Embeddable;
import java.io.Serializable;

/**
 * Alamat
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 02 Januari 2020
 */
@Data
@Embeddable
public class Location implements Serializable {
    private String country;
    private String province;
    private String city;
    private String district;
}
