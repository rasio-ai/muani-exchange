package com.rasio.account.entity;

import com.rasio.shared.constant.CertifiedBusinessStatus;
import com.rasio.shared.constant.MemberLevelEnum;

import lombok.Data;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 26 Februari 2020
 */
@Data
public class CertifiedBusinessInfo {
    private MemberLevelEnum memberLevel;
    private CertifiedBusinessStatus certifiedBusinessStatus;
    private String email;
    /**
     * * Alasan tidak lolos peninjauan
     */
    private String detail;
    /**
     *
     * Alasan penarikan dana jaminan
     */
    private String reason ;
}
