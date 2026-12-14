package com.rasio.otc.entity;

import lombok.Data;
import org.hibernate.validator.constraints.NotBlank;

import javax.validation.constraints.NotNull;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 2020-01-22
 */
@Data
public class AppealApply {
    @NotNull(message = "Parameter wajib belum diisi.")
    private String orderSn;
    @NotBlank(message = "Alasan sengketa wajib diisi.")
    private String remark;
}
