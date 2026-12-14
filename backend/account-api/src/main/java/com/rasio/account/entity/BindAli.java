package com.rasio.account.entity;

import lombok.Data;
import org.hibernate.validator.constraints.NotBlank;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 16 Januari 2020
 */
@Data
public class BindAli {
    @NotBlank(message = "{BindAli.realName.null}")
    private String realName;
    @NotBlank(message = "{BindAli.ali.null}")
    private String ali;
    @NotBlank(message = "{BindAli.jyPassword.null}")
    private String jyPassword;
    /** Kode QR Alipay untuk menerima pembayaran */
    private String qrCodeUrl;
}
