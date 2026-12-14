package com.rasio.shared.vo;

import com.rasio.shared.constant.PromotionLevel;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberPromotion;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

import javax.persistence.*;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Date;

/**
 * Rincian bonus rujukan pendaftaran
 */
@Data
public class RegisterPromotionVO {

   /**
     * Pengguna yang dirujuk
     */
    private BigInteger id ;

    private String presentee ;

    private String presenteeRealName;

    private String presenteeEmail;

    private String presenteePhone;

    @JsonFormat(timezone = "GMT+8",pattern = "yyyy-MM-dd HH:mm:ss")
    private Date promotionTime;

   /**
    * Tingkat 1
    *
   ONE("Tingkat 1"),
   *
    * Tingkat 2
    *
   TWO("Tingkat 2")
   *
    * Tingkat 3
    *
   THREE("Tingkat 3");
    */
    private int promotionLevel;

    private BigDecimal reward ;

    private String unit ;

}
