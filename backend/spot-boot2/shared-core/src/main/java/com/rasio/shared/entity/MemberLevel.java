package com.rasio.shared.entity;

import lombok.Data;
import org.hibernate.validator.constraints.NotBlank;

import javax.persistence.*;
import javax.validation.constraints.NotNull;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description Entitas tingkat keanggotaan
 * @date 2019/12/26 17:12
 */
@Data
@Entity
@Table(name = "member_level")
public class MemberLevel {
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Id
    private Long id;
    @NotBlank(message = "Nama tingkat keanggotaan wajib diisi")
    private String name;
    @NotNull(message = "Tentukan apakah ini tingkat bawaan")
    private Boolean isDefault;
    private String remark;

}
