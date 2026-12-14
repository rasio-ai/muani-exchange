package com.rasio.exchange.api.job;


import com.rasio.exchange.core.entity.ExchangeCoin;
import com.rasio.exchange.core.entity.ExchangeOrder;
import com.rasio.exchange.core.service.ExchangeCoinService;
import com.rasio.exchange.core.service.ExchangeOrderService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class OrderUpdateJob {
    @Autowired
    private ExchangeOrderService orderService;
    @Autowired
    private ExchangeCoinService coinService;
    private Logger logger = LoggerFactory.getLogger(OrderUpdateJob.class);

    // Periksa order yang melewati batas waktu setiap 5 menit
    @Scheduled(fixedRate = 300*1000)
    public void autoCancelOrder(){
        logger.info("start autoCancelOrder...");
        List<ExchangeCoin> coinList = coinService.findAllEnabled();
        coinList.forEach(coin->{
            if(coin.getMaxTradingTime() > 0){
                List<ExchangeOrder> orders =  orderService.findOvertimeOrder(coin.getSymbol(), coin.getMaxTradingTime());
                orders.forEach(order -> {
                    orderService.requestCancel(order.getOrderId());
                    logger.info("orderId:"+order.getOrderId()+",time:"+order.getTime());
                });
            }
        });
        logger.info("end autoCancelOrder...");
    }


}
