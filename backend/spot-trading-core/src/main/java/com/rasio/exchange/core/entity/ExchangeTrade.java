package com.rasio.exchange.core.entity;

import com.alibaba.fastjson.JSON;
import lombok.Data;
import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Informasi hasil pencocokan perdagangan
 */
@Data
public class ExchangeTrade implements Serializable{
    private String symbol;
    private BigDecimal price;
    private BigDecimal amount;
    private BigDecimal buyTurnover;
    private BigDecimal sellTurnover;
    private ExchangeOrderDirection direction;
    private String buyOrderId;
    private String sellOrderId;
    private Long time;
    /**
     * E1: deterministic fill id assigned by the durable matcher journal
     * (symbol:epoch:commandSeq:index). null when the matcher runs without durability;
     * settlement uses it to ignore re-delivered fills (exactly-once effect).
     */
    private String tradeId;
    @Override
    public String toString() {
        return  JSON.toJSONString(this);
    }
}
