package com.rasio.account.entity;

import lombok.Data;
import org.hibernate.validator.constraints.Length;
import org.hibernate.validator.constraints.NotBlank;

import javax.validation.constraints.NotNull;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 08 Januari 2020
 */
@Data
public class LoginByPhone {
    /**
     * Nomor ponsel Tiongkok daratan terdiri dari 11 digit. Format: 3 digit awal mengikuti pola tetap + 8 digit bebas
     * Pola 3 digit awal dalam metode ini:
     * 13+digit bebas
     * 15+digit bebas selain 4
     * 18+digit bebas
     * 17+digit bebas
     * 147
     */
    /*@Pattern(regexp = "^((13[0-9])|(15[^4])|(18[0-9])|(17[0-9])|(147))\\d{8}$", message = "{LoginByPhone.phone.pattern}")*/
    @NotBlank(message = "{LoginByPhone.phone.null}")
    private String phone;

    @NotBlank(message = "{LoginByPhone.password.null}")
    @Length(min = 6, max = 20, message = "{LoginByPhone.password.length}")
    private String password;

    @NotBlank(message = "{LoginByPhone.username.null}")
    @Length(min = 3, max = 20, message = "{LoginByPhone.username.length}")
    private String username;

    @NotBlank(message = "{LoginByPhone.country.null}")
    private String country;


    @NotBlank(message = "{LoginByPhone.code.null}")
    private String code;

    private String promotion;

    //Penanda mitra super: 0 pengguna biasa, 1 mitra super
    private String superPartner ;
    //Penanda data verifikasi kedua NetEase Cloud
    private String validate ;
    //Tiket verifikasi anti-bot Tencent Cloud
    private String ticket ;
    //String acak verifikasi anti-bot Tencent Cloud
    private  String randStr ;

}
