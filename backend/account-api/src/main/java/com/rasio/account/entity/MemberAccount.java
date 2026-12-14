package com.rasio.account.entity;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.entity.Alipay;
import com.rasio.shared.entity.BankInfo;
import com.rasio.shared.entity.WechatPay;

import lombok.Builder;
import lombok.Data;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 2020-01-16
 */
@Builder
@Data
public class MemberAccount {
    private String realName;
    private BooleanEnum bankVerified;
    private BooleanEnum aliVerified;
    private BooleanEnum wechatVerified;
    private BankInfo bankInfo;
    private Alipay alipay;
    private WechatPay wechatPay;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean goPayEnabled;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String goPayPhone;
}
