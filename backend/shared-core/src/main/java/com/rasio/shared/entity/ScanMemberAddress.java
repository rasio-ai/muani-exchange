package com.rasio.shared.entity;

import com.rasio.shared.entity.ScanMemberAddress;

import lombok.Builder;
import lombok.Data;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 26 Januari 2020
 */
@Builder
@Data
public class ScanMemberAddress {
    private long id;
    private String unit;
    private String remark;
    private String address;

    public static ScanMemberAddress toScanMemberAddress(MemberAddress memberAddress) {
        return ScanMemberAddress.builder().id(memberAddress.getId())
                .address(memberAddress.getAddress())
                .remark(memberAddress.getRemark())
                .unit(memberAddress.getCoin().getUnit())
                .build();
    }
}
