package com.rasio.otc.entity;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.rasio.shared.entity.Alipay;
import com.rasio.shared.entity.BankInfo;
import com.rasio.shared.entity.WechatPay;

import lombok.Builder;
import lombok.Data;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 2020-01-20
 */
@Builder
@Data
public class PayInfo {
    private String realName;
    private Alipay alipay;
    private WechatPay wechatPay;
    private BankInfo bankInfo;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String goPayPhone;
}
