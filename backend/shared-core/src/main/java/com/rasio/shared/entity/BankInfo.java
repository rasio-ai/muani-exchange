package com.rasio.shared.entity;

import lombok.Data;

import javax.persistence.Embeddable;
import java.io.Serializable;

/**
 * Informasi kartu bank
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 16 Januari 2020
 */
@Data
@Embeddable
public class BankInfo implements Serializable {
    private static final long serialVersionUID = -5602439827000928628L;
    /**
     * Bank
     */
    private String bank;
    /**
     * Kantor cabang bank
     */
    private String branch;
    /**
     * Nomor kartu bank
     */
    private String cardNo;
}
