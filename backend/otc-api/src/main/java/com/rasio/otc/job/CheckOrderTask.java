package com.rasio.otc.job;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.rasio.shared.entity.Order;
import com.rasio.shared.service.OrderService;

import java.util.List;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 2020-01-22
 */
@Component
@Slf4j
public class CheckOrderTask {
    @Autowired
    private OrderService orderService;

    @Scheduled(fixedRate = 60000)
    public void checkExpireOrder() {
        log.info("Mulai cek pesanan kedaluwarsa.");
        List<Order> list = orderService.checkExpiredOrder();
        list.stream().forEach(x -> {
                    try {
                        orderService.cancelOrderTask(x);
                    } catch (Exception e) {
                        e.printStackTrace();
                        log.warn("Gagal membatalkan pesanan {} secara otomatis.", x.getOrderSn());
                    }
                }
        );
        log.info("Selesai cek pesanan kedaluwarsa.");
    }
}
