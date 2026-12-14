package com.rasio.exchange.core.service;

import com.rasio.exchange.core.entity.ExchangeOrderDetail;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

/** Detail eksekusi dibaca dari transaksi SQL yang sama dengan mutasi saldo. */
@Service
public class ExchangeOrderDetailService {
    private final JdbcTemplate jdbc;

    public ExchangeOrderDetailService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<ExchangeOrderDetail> findAllByOrderId(String orderId) {
        return jdbc.query("SELECT trade_id, price, amount, turnover, fee, time FROM spot_order_fill "
                        + "WHERE order_id = ? ORDER BY time, trade_id", (row, index) -> {
            ExchangeOrderDetail detail = new ExchangeOrderDetail();
            detail.setOrderId(orderId);
            detail.setTradeId(row.getString("trade_id"));
            detail.setId(ExchangeOrderDetail.detailId(orderId, detail.getTradeId()));
            detail.setPrice(row.getBigDecimal("price"));
            detail.setAmount(row.getBigDecimal("amount"));
            detail.setTurnover(row.getBigDecimal("turnover"));
            detail.setFee(row.getBigDecimal("fee"));
            detail.setTime(row.getLong("time"));
            return detail;
        }, orderId);
    }

    public boolean matchesFill(String orderId, String tradeId, java.math.BigDecimal price, java.math.BigDecimal amount,
                               java.math.BigDecimal turnover, long time) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM spot_order_fill WHERE order_id = ? AND trade_id = ? "
                        + "AND price = ? AND amount = ? AND turnover = ? AND time = ?", Integer.class,
                orderId, tradeId, price, amount, turnover, time) == 1;
    }

    public boolean existsFill(String orderId, String tradeId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM spot_order_fill WHERE order_id = ? AND trade_id = ?",
                Integer.class, orderId, tradeId) == 1;
    }
}
