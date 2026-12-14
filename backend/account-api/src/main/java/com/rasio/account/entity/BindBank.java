package com.rasio.account.entity;

import lombok.Data;
import org.hibernate.validator.constraints.Length;
import org.hibernate.validator.constraints.NotBlank;

import javax.validation.constraints.Pattern;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 2020-01-16
 */
@Data
public class BindBank {
    @NotBlank(message = "{BindBank.realName.null}")
    private String realName;
    @NotBlank(message = "{BindBank.bank.null}")
    @Length(max = 100, message = "Nama bank maksimal 100 karakter.")
    private String bank;
    @Length(max = 100, message = "Nama cabang maksimal 100 karakter.")
    private String branch;
    @NotBlank(message = "{BindBank.cardNo.null}")
    @Pattern(regexp = "[0-9]{8,19}", message = "Nomor rekening harus berisi 8 sampai 19 angka.")
    private String cardNo;
    @NotBlank(message = "{BindBank.jyPassword.null}")
    @Length(max = 20, message = "Kata sandi dana maksimal 20 karakter.")
    private String jyPassword;
}
