package com.rasio.shared.entity;

import lombok.Data;

import javax.persistence.Embeddable;
import java.io.Serializable;

/**
 * Informasi Alipay
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 16 Januari 2020
 */
@Data
@Embeddable
public class Alipay implements Serializable {
    private static final long serialVersionUID = 8317734763036284945L;
    /**
     * Akun Alipay
     */
    private String aliNo;
    /**
     * Kode QR Alipay untuk menerima pembayaran
     */
    private String qrCodeUrl;
}
