package com.rasio.shared.entity.transform;

import lombok.Builder;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

import com.rasio.shared.constant.AdvertiseControlStatus;
import com.rasio.shared.constant.AdvertiseType;
import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.PriceType;
import com.rasio.shared.entity.Advertise;
import com.rasio.shared.entity.Country;


/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 09 Januari 2020
 */
@Builder
@Data
public class MemberAdvertiseDetail implements Serializable{

    private Long id;

    private Long coinId;

    private String coinName;

    private String coinNameCn;

    private String coinUnit;

    private Country country;

    private PriceType priceType;


    /**
     * Harga transaksi (berubah secara real time)
     */
    private BigDecimal price;

    /**
     * Jenis iklan: 0: beli; 1: jual
     */
    private AdvertiseType advertiseType;


    /**
     * Nilai minimum per transaksi
     */
    private BigDecimal minLimit;

    /**
     * Nilai maksimum per transaksi
     */
    private BigDecimal maxLimit;

    /**
     * Catatan
     */
    private String remark;

    /**
     * Tenggat pembayaran dalam menit
     */
    private Integer timeLimit;

    /**
     * Persentase premi
     */
    private BigDecimal premiseRate;


    /**
     * Metode pembayaran (dipisahkan dengan koma ASCII)
     */
    private String payMode;


    /**
     * Status iklan
     */
    private AdvertiseControlStatus status ;

    private BigDecimal number;

    /**
     * Harga pasar
     */
    private BigDecimal marketPrice;

    private BooleanEnum auto;

    private String autoword;

    public static MemberAdvertiseDetail toMemberAdvertiseDetail(Advertise advertise){
        return MemberAdvertiseDetail.builder()
                .id(advertise.getId())
                .advertiseType(advertise.getAdvertiseType())
                .coinId(advertise.getCoin().getId())
                .coinName(advertise.getCoin().getName())
                .coinNameCn(advertise.getCoin().getNameCn())
                .coinUnit(advertise.getCoin().getUnit())
                .country(advertise.getCountry())
                .auto(advertise.getAuto())
                .maxLimit(advertise.getMaxLimit())
                .minLimit(advertise.getMinLimit())
                .number(advertise.getNumber())
                .payMode(advertise.getPayMode())
                .premiseRate(advertise.getPremiseRate())
                .price(advertise.getPrice())
                .priceType(advertise.getPriceType())
                .remark(advertise.getRemark())
                .status(advertise.getStatus())
                .timeLimit(advertise.getTimeLimit())
                .autoword(advertise.getAutoword())
                .build();
    }


}
