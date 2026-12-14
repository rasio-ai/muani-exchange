package com.rasio.shared.entity;

import cn.afterturn.easypoi.excel.annotation.Excel;
import lombok.Data;
import org.hibernate.validator.constraints.NotBlank;

import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.CommonStatus;

import javax.persistence.*;
import java.math.BigDecimal;

/**
 * Aset OTC
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 09 Januari 2020
 */
@Entity
@Data
public class OtcCoin {
    @Excel(name = "ID aset OTC", orderNum = "1", width = 20)
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    @Excel(name = "Nama aset OTC", orderNum = "1", width = 20)
    @NotBlank(message = "Nama aset wajib diisi")
    private String name;

    /**
     * Bahasa Tionghoa
     */
    @Excel(name = "Nama satuan aset OTC dalam bahasa Tionghoa", orderNum = "1", width = 20)
    @NotBlank(message = "Nama dalam bahasa Tionghoa wajib diisi")
    private String nameCn;

    /**
     * Singkatan
     */
    @Excel(name = "Satuan aset OTC", orderNum = "1", width = 20)
    @NotBlank(message = "Satuan wajib diisi")
    private String unit;

    /**
     * Status
     */
    @Enumerated(EnumType.ORDINAL)
    private CommonStatus status = CommonStatus.NORMAL;

    /**
     * Tarif biaya transaksi
     */
    @Column(columnDefinition = "decimal(18,6) comment 'Tarif biaya transaksi'")
    private BigDecimal jyRate;

    @Column(columnDefinition = "decimal(18,8) comment 'Jumlah minimum untuk menerbitkan iklan jual'")
    private BigDecimal sellMinAmount;

    @Column(columnDefinition = "decimal(18,8) comment 'Jumlah minimum untuk menerbitkan iklan beli'")
    private BigDecimal buyMinAmount;

    @Excel(name = "Satuan aset OTC", orderNum = "1", width = 20)
    private int sort;

    /** Apakah aset ini merupakan koin platform */
    @Enumerated(EnumType.ORDINAL)
    private BooleanEnum isPlatformCoin=BooleanEnum.IS_FALSE;
}
