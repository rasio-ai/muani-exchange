package com.rasio.account.entity;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 07 Maret 2020
 */
@Data
@Builder
public class TransferAddressInfo {
    private List<Map<String,Object>> info;
    private BigDecimal balance;//Saldo tersedia
}
