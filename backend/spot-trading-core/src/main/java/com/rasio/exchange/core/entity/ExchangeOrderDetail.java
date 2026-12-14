package com.rasio.exchange.core.entity;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;

@Data
@Document(collection = "exchange_order_detail")
public class ExchangeOrderDetail {
    /**
     * E1: set to {@code orderId + ":" + tradeId} for fills of the durable matcher, which makes the Mongo
     * primary key itself the idempotency guard (a re-delivered fill fails with DuplicateKeyException).
     * null for legacy fills: Mongo then generates an ObjectId as before.
     */
    @Id
    private String id;
    private String orderId;
    private BigDecimal price;
    private BigDecimal amount;
    private BigDecimal turnover;
    private BigDecimal fee;
    //Waktu eksekusi
    private long time;
    /** E1: id of the matcher fill this detail settles (null for legacy rows / non-durable matcher). */
    private String tradeId;

    public static String detailId(String orderId, String tradeId) {
        return orderId + ":" + tradeId;
    }
}
