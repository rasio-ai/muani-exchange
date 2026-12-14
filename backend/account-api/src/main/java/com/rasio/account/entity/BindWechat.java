package com.rasio.account.entity;

import lombok.Data;
import org.hibernate.validator.constraints.NotBlank;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 16 Januari 2020
 */
@Data
public class BindWechat {
    @NotBlank(message = "{BindWechat.realName.null}")
    private String realName;
    @NotBlank(message = "{BindWechat.wechat.null}")
    private String wechat;
    @NotBlank(message = "{BindWechat.jyPassword.null}")
    private String jyPassword;
    /** Kode QR WeChat untuk menerima pembayaran */
    private String qrCodeUrl;
}
