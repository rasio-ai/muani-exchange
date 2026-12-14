package com.rasio.shared.entity;

import lombok.Data;

import javax.persistence.Embeddable;
import java.io.Serializable;

/**
 * Informasi WeChat
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 16 Januari 2020
 */
@Data
@Embeddable
public class WechatPay implements Serializable {
    private static final long serialVersionUID = 1511509989072675896L;
    /**
     * ID WeChat
     */
    private String wechat;


    /**
     * Kode QR WeChat untuk menerima pembayaran
     */
    private String qrWeCodeUrl;
}
