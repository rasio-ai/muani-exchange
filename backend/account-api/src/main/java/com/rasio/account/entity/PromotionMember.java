package com.rasio.account.entity;

import com.rasio.shared.constant.PromotionLevel;
import com.rasio.shared.constant.RealNameStatus;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Builder;
import lombok.Data;

import java.util.Date;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 20 Maret 2020
 */
@Data
@Builder
public class PromotionMember {
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
    private String username;
    private PromotionLevel level;
    private RealNameStatus realNameStatus = RealNameStatus.NOT_CERTIFIED;
}
